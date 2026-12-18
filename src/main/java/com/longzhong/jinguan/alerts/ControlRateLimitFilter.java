package com.longzhong.jinguan.alerts;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.security.JwtAuthFilter;
import com.longzhong.jinguan.security.SecurityFilterChainCustomizer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** 控制面限流:已认证主体与来源 IP 固定窗口;超限 429 + Retry-After,并记录审计。 */
@Component
public class ControlRateLimitFilter extends OncePerRequestFilter
    implements SecurityFilterChainCustomizer {

  private static final Logger log = LoggerFactory.getLogger(ControlRateLimitFilter.class);
  private static final long WINDOW_SECONDS = 60;

  private final com.github.benmanes.caffeine.cache.Cache<String, AtomicLong> counters;
  private final com.github.benmanes.caffeine.cache.Cache<String, AtomicInteger> active;
  private final ObjectMapper mapper;
  private final AuditRecorder recorder;
  private final int perMinute;
  private final int maxConcurrent;
  private final boolean trustedProxy;

  public ControlRateLimitFilter(
      ObjectMapper mapper,
      AuditRecorder recorder,
      @Value("${jinguan.control.rate-limit.per-minute:600}") int perMinute,
      @Value("${jinguan.control.rate-limit.max-concurrent:200}") int maxConcurrent,
      @Value("${jinguan.control.rate-limit.trusted-proxy:false}") boolean trustedProxy) {
    super();
    this.mapper = mapper;
    this.recorder = recorder;
    this.perMinute = perMinute;
    this.trustedProxy = trustedProxy;
    this.counters =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(WINDOW_SECONDS))
            .maximumSize(200_000)
            .build();
    this.active =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofSeconds(WINDOW_SECONDS))
            .maximumSize(200_000)
            .build();
    this.maxConcurrent = maxConcurrent;
  }

  @jakarta.annotation.PostConstruct
  void validateBounds() {
    if (maxConcurrent <= 0) {
      throw new IllegalStateException("控制面并发上限必须为正数: " + maxConcurrent);
    }
  }

  /** 认证后执行限流，避免读取未校验的请求身份。 */
  @Override
  public void customize(HttpSecurity http) {
    http.addFilterAfter(this, JwtAuthFilter.class);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (!applies(request) || perMinute <= 0) {
      chain.doFilter(request, response);
      return;
    }
    List<String> buckets = bucketKeys(request);
    String limitedBucket = null;
    for (String bucket : buckets) {
      if (incrementCounter(bucket) > perMinute && limitedBucket == null) {
        limitedBucket = bucket;
      }
    }
    if (limitedBucket != null) {
      response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
      response.setHeader("Retry-After", Long.toString(WINDOW_SECONDS));
      response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
      mapper.writeValue(
          response.getOutputStream(),
          ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "控制面请求过于频繁,请稍后再试"));
      try {
        recorder.record(
            AuditActor.system(),
            AuditActions.RATE_LIMITED,
            "rate-limit",
            limitedBucket,
            null,
            null,
            Map.of("path", request.getRequestURI(), "limit", perMinute),
            "DENIED");
      } catch (RuntimeException e) {
        log.warn("限流审计写入失败: {}", e.getMessage());
      }
      return;
    }
    // 并发上限按身份主桶计(认证主体桶在前,未认证即来源 IP 桶)。
    AtomicInteger inFlight = active.get(buckets.get(0), key -> new AtomicInteger());
    if (inFlight.incrementAndGet() > maxConcurrent) {
      inFlight.decrementAndGet();
      reject(
          request,
          response,
          HttpStatus.TOO_MANY_REQUESTS,
          "控制面并发超过上限,请稍后再试",
          buckets.get(0),
          maxConcurrent);
      return;
    }
    try {
      chain.doFilter(request, response);
    } finally {
      inFlight.decrementAndGet();
    }
  }

  private void reject(
      HttpServletRequest request,
      HttpServletResponse response,
      HttpStatus status,
      String detail,
      String bucket,
      int limit)
      throws IOException {
    response.setStatus(status.value());
    response.setHeader("Retry-After", Long.toString(WINDOW_SECONDS));
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    mapper.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(status, detail));
    try {
      recorder.record(
          AuditActor.system(),
          AuditActions.RATE_LIMITED,
          "rate-limit",
          bucket,
          null,
          null,
          Map.of("path", request.getRequestURI(), "limit", limit),
          "DENIED");
    } catch (RuntimeException e) {
      log.warn("限流审计写入失败: {}", e.getMessage());
    }
  }

  /** 增加指定限流桶的请求计数并返回新值。 */
  private long incrementCounter(String bucket) {
    return counters.get(bucket, key -> new AtomicLong()).incrementAndGet();
  }

  private static boolean applies(HttpServletRequest request) {
    String path = request.getRequestURI();
    return path.startsWith("/control/")
        || path.startsWith("/ingest/")
        || path.startsWith("/admin/");
  }

  private List<String> bucketKeys(HttpServletRequest request) {
    String ipBucket = "ip:" + clientIp(request);
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.isAuthenticated()) {
      Object principal = auth.getPrincipal();
      if (principal instanceof com.longzhong.jinguan.security.JwtService.LoginUser user) {
        return List.of("tenant:" + user.subject(), ipBucket);
      }
      if (principal != null) {
        return List.of("principal:" + principal, ipBucket);
      }
    }
    return List.of(ipBucket);
  }

  private String clientIp(HttpServletRequest request) {
    if (trustedProxy) {
      String forwarded = request.getHeader("X-Forwarded-For");
      if (forwarded != null && !forwarded.isBlank()) {
        return forwarded.split(",")[0].trim();
      }
    }
    return request.getRemoteAddr();
  }
}
