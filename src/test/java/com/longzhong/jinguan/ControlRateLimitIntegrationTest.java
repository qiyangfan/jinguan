package com.longzhong.jinguan;

import com.longzhong.jinguan.alerts.ControlRateLimitFilter;
import com.longzhong.jinguan.common.ControlExceptionHandler;
import com.longzhong.jinguan.common.UpstreamTimeoutException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 控制面抗滥用与调度器租约:429/Retry-After、413、单实例租约。 */
@org.springframework.boot.test.context.SpringBootTest
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-control-ratelimit;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.service-auth.local-token=test-service-token",
      "jinguan.alerts.operational-token=ops-token",
      "jinguan.control.rate-limit.per-minute=3",
      "jinguan.control.max-request-bytes=1024"
    })
// 断言集中在 ControlTestSupport.expect*;限流按固定测试 IP 分桶。
@SuppressWarnings({
  "PMD.ExcessiveImports",
  "PMD.TooManyMethods",
  "PMD.DoNotUseThreads",
  "PMD.UnitTestShouldIncludeAssert",
  "PMD.AvoidUsingHardCodedIP",
  "PMD.AvoidDuplicateLiterals"
})
class ControlRateLimitIntegrationTest extends ControlTestSupport {

  @RestController
  static class TimeoutController {

    @GetMapping("/admin/test/upstream-timeout")
    String timeout() {
      throw new UpstreamTimeoutException("上游读取超时");
    }
  }

  @Autowired JdbcTemplate jdbc;
  @Autowired com.longzhong.jinguan.lease.SchedulerLeaseRepository leaseRepository;
  @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
  @Autowired com.longzhong.jinguan.lease.LeaseService leaseService;
  @Autowired com.longzhong.jinguan.audit.AuditRecorder auditRecorder;
  @Autowired tools.jackson.databind.ObjectMapper objectMapper;

  String adminToken;

  ExecutorService executor;

  @BeforeAll
  void login() {
    adminToken = issue("limit-admin", "ADMIN").access();
  }

  @AfterEach
  void stopExecutor() {
    if (executor != null) {
      executor.shutdownNow();
    }
  }

  @Test
  @Order(1)
  void authenticatedSubjectRateLimitReturns429WithRetryAfter() throws Exception {
    expectStatus(200, getFrom("/admin/audit-events", "10.9.9.1"));
    expectStatus(200, getFrom("/admin/audit-events", "10.9.9.1"));
    expectStatus(200, getFrom("/admin/audit-events", "10.9.9.1"));
    MvcResult limited = getFrom("/admin/audit-events", "10.9.9.1");
    expectStatus(429, limited);
    expectTrue("60".equals(limited.getResponse().getHeader("Retry-After")), "429 必须带 Retry-After");
    Integer audited =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM control_audit_log WHERE action = 'RATE_LIMITED'", Integer.class);
    expectTrue(audited != null && audited >= 1, "限流必须审计");
    expectTypeOf(limited, "application/problem+json");
  }

  @Test
  @Order(2)
  void untrustedServiceIdCannotBypassIpRateLimit() throws Exception {
    for (int i = 0; i < 3; i++) {
      expectStatus(200, serviceGetFrom("kongming", "/control/v1/snapshot", "127.0.0.1"));
    }
    MvcResult limited = serviceGetFrom("forged-service", "/control/v1/snapshot", "127.0.0.1");
    expectStatus(429, limited);
    expectTrue("60".equals(limited.getResponse().getHeader("Retry-After")), "伪造服务身份不得绕过 IP 限流");
  }

  @Test
  @Order(3)
  void authenticatedAdminIsRateLimitedAcrossIpAddresses() throws Exception {
    String token = issue("rate-limit-subject", "ADMIN").access();
    for (int i = 1; i <= 3; i++) {
      expectStatus(200, getFrom("/admin/audit-events", "10.9.10." + i, token));
    }

    MvcResult limited = getFrom("/admin/audit-events", "10.9.10.4", token);

    expectStatus(429, limited);
    expectTrue("60".equals(limited.getResponse().getHeader("Retry-After")), "同一已认证主体应共享限流窗口");
  }

  @Test
  @Order(4)
  void authenticatedUsersShareIpRateLimit() throws Exception {
    for (int i = 1; i <= 3; i++) {
      String token = issue("shared-ip-user-" + i, "ADMIN").access();
      expectStatus(200, getFrom("/admin/audit-events", "10.9.11.1", token));
    }

    String fourthToken = issue("shared-ip-user-4", "ADMIN").access();
    MvcResult limited = getFrom("/admin/audit-events", "10.9.11.1", fourthToken);

    expectStatus(429, limited);
    expectTrue("60".equals(limited.getResponse().getHeader("Retry-After")), "共享来源 IP 应触发限流");
  }

  @Test
  @Order(5)
  void oversizedControlRequestIsRejectedWith413() throws Exception {
    String token = issue("size-limit-admin", "ADMIN").access();
    String bigName = "x".repeat(2000);
    MvcResult tooLarge =
        mvc.perform(
                postFrom("/admin/tenants", "10.9.12.1", token)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .content(
                        "{\"tenantKey\":\"big\",\"name\":\"" + bigName + "\",\"reason\":\"r\"}"))
            .andReturn();
    expectStatus(413, tooLarge);
    Integer created =
        jdbc.queryForObject("SELECT COUNT(*) FROM tenants WHERE tenant_key = 'big'", Integer.class);
    expectTrue(created != null && created == 0, "超限请求不得落库");
  }

  @Test
  @Order(6)
  void leaseAllowsSingleOwnerAndExpiresForTakeover() throws Exception {
    com.longzhong.jinguan.lease.LeaseService secondOwner =
        new com.longzhong.jinguan.lease.LeaseService(leaseRepository, transactionManager);
    expectTrue(leaseService.tryAcquire("test-lease", Duration.ofMinutes(5)), "首个持有者应取得租约");
    expectTrue(!secondOwner.tryAcquire("test-lease", Duration.ofMinutes(5)), "第二个持有者应被拒绝");
    jdbc.update(
        "UPDATE scheduler_leases SET expires_at = ? WHERE name = 'test-lease'",
        Timestamp.from(Instant.now().minusSeconds(10)));
    expectTrue(secondOwner.tryAcquire("test-lease", Duration.ofMinutes(5)), "过期租约应可被抢占");
    String token = issue("lease-admin", "ADMIN").access();
    expectStatus(200, getFrom("/admin/audit-events", "10.9.10.10", token));
  }

  @Test
  @Order(5)
  void upstreamTimeoutReturns504WithRetryAfter() throws Exception {
    MockMvc standalone =
        MockMvcBuilders.standaloneSetup(new TimeoutController())
            .setControllerAdvice(new ControlExceptionHandler())
            .build();
    MvcResult timeout =
        standalone.perform(MockMvcRequestBuilders.get("/admin/test/upstream-timeout")).andReturn();
    expectStatus(504, timeout);
    expectTrue("60".equals(timeout.getResponse().getHeader("Retry-After")), "504 必须带 Retry-After");
  }

  @Test
  @Order(6)
  void concurrentControlRequestsAreBoundedPerBucket() throws Exception {
    ControlRateLimitFilter filter =
        new ControlRateLimitFilter(objectMapper, auditRecorder, 100, 1, false);
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    executor = Executors.newSingleThreadExecutor();

    FilterChain blocking =
        (request, response) -> {
          entered.countDown();
          try {
            if (!release.await(5, TimeUnit.SECONDS)) {
              throw new ServletException("并发测试等待超时");
            }
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServletException("并发测试等待被打断", e);
          }
        };
    executor.submit(
        () -> {
          try {
            filter.doFilter(newRequest("10.9.9.20"), new MockHttpServletResponse(), blocking);
          } catch (ServletException | IOException e) {
            throw new IllegalStateException("首个并发请求失败", e);
          }
        });
    expectTrue(entered.await(5, TimeUnit.SECONDS), "首个请求应进入业务链");

    MockHttpServletResponse second = new MockHttpServletResponse();
    filter.doFilter(newRequest("10.9.9.20"), second, (request, response) -> {});
    expectStatus(429, second);
    expectTrue("60".equals(second.getHeader("Retry-After")), "并发超限必须带 Retry-After");
    release.countDown();
  }

  private MockHttpServletRequest newRequest(String remoteAddr) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/audit-events");
    request.setRemoteAddr(remoteAddr);
    return request;
  }

  private void expectStatus(int expected, MockHttpServletResponse response) {
    expectTrue(
        expected == response.getStatus(), "状态应为 " + expected + ", 实际 " + response.getStatus());
  }

  private MvcResult getFrom(String path, String remoteAddr) throws Exception {
    return mvc.perform(getTo(path, remoteAddr, adminToken)).andReturn();
  }

  private MvcResult getFrom(String path, String remoteAddr, String token) throws Exception {
    return mvc.perform(getTo(path, remoteAddr, token)).andReturn();
  }

  private MockHttpServletRequestBuilder getTo(String path, String remoteAddr, String token) {
    return MockMvcRequestBuilders.get(path)
        .header("Authorization", "Bearer " + token)
        .with(
            request -> {
              request.setRemoteAddr(remoteAddr);
              return request;
            });
  }

  private MockHttpServletRequestBuilder postFrom(String path, String remoteAddr, String token) {
    return MockMvcRequestBuilders.post(path)
        .header("Authorization", "Bearer " + token)
        .with(
            request -> {
              request.setRemoteAddr(remoteAddr);
              return request;
            });
  }

  private MvcResult serviceGetFrom(String serviceId, String path, String remoteAddr)
      throws Exception {
    return mvc.perform(
            MockMvcRequestBuilders.get(path)
                .header("Authorization", "Bearer " + SERVICE_TOKEN)
                .header(SERVICE_ID_HEADER, serviceId)
                .with(
                    request -> {
                      request.setRemoteAddr(remoteAddr);
                      return request;
                    }))
        .andReturn();
  }

  void expectTypeOf(MvcResult result, String expected) {
    String actual = result.getResponse().getContentType();
    expectTrue(
        actual != null && actual.contains(expected),
        "Content-Type 应为 " + expected + ", 实际 " + actual);
  }
}
