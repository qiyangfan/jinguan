package com.longzhong.jinguan.security;

import com.longzhong.jinguan.common.ClientIps;
import com.longzhong.jinguan.common.FixedWindowRateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** OIDC 登录入口按 IP 做固定窗口限流；仅在配置可信代理时读取 X-Forwarded-For。 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

  private final FixedWindowRateLimiter counters;
  private final ObjectMapper mapper;
  private final int oidcPerMinute;
  private final boolean trustedProxy;

  public AuthRateLimitFilter(
      ObjectMapper mapper,
      @Value("${jinguan.security.rate-limit.login-per-minute}") int oidcPerMinute,
      @Value("${jinguan.security.rate-limit.trusted-proxy}") boolean trustedProxy) {
    super();
    this.mapper = mapper;
    this.oidcPerMinute = oidcPerMinute;
    this.trustedProxy = trustedProxy;
    this.counters = new FixedWindowRateLimiter(100_000);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    int limit = limitFor(request);
    if (limit < 0) {
      chain.doFilter(request, response);
      return;
    }
    String bucket = ClientIps.resolve(request, trustedProxy) + ":" + request.getRequestURI();
    if (counters.increment(bucket) > limit) {
      response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
      response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
      mapper.writeValue(
          response.getOutputStream(),
          ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁,请稍后再试"));
      return;
    }
    chain.doFilter(request, response);
  }

  private int limitFor(HttpServletRequest request) {
    return switch (request.getRequestURI()) {
      case "/auth/oidc/start", "/auth/oidc/callback", "/auth/break-glass" -> oidcPerMinute;
      default -> -1;
    };
  }
}
