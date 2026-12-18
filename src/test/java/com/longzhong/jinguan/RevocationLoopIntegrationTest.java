package com.longzhong.jinguan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/** 验证欠费停服、终态吊销、重绑限制和同步水位。 */
@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-revoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
      "jinguan.service-auth.local-token=test-service-token",
    })
class RevocationLoopIntegrationTest extends RefreshTestSupport {

  private static final String AUTHORIZATION = "Authorization";
  private static final String BEARER = "Bearer ";

  @Autowired MockMvc mvc;
  @Autowired com.longzhong.jinguan.user.SuspensionService suspensions;

  String adminToken;

  private String loginAs(String username) {
    String subject = "sub-" + username;
    var principal =
        principals
            .findById(subject)
            .orElseGet(
                () ->
                    principals.save(
                        com.longzhong.jinguan.user.PrincipalEntity.jit(subject, username)));
    if (username.contains("admin")) {
      principal.syncRole("ADMIN");
      principal = principals.save(principal);
    }
    return tokenIssuer.issue(principal).access();
  }

  private long currentVersion() {
    return suspensions.keyRevocationVersion();
  }

  @Test
  @Order(1)
  void emptyStateWatermarkIsZero() throws Exception {
    adminToken = loginAs("revoke-admin"); // 首用户 ADMIN
    loginAs("revoke-user"); // subject=sub-revoke-user
    // 名单语义仍由数据库水位承载；旧 HTTP 端点由防回流用例验证 404。
    Assertions.assertEquals(0, suspensions.keyRevocationVersion(), "空态水位为 0");
  }

  @Test
  @Order(2)
  void insufficientIngestSuspendsAllKeysVersionBumps() throws Exception {
    mvc.perform(
        post("/admin/key-bindings")
            .header(AUTHORIZATION, BEARER + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"keyId\":\"mk-loop-1\",\"subject\":\"sub-revoke-user\"}"));
    mvc.perform(
        post("/admin/key-bindings")
            .header(AUTHORIZATION, BEARER + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"keyId\":\"mk-loop-2\",\"subject\":\"sub-revoke-user\"}"));
    mvc.perform(
        post("/wallet/admin/credit")
            .header(AUTHORIZATION, BEARER + adminToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"subject\":\"sub-revoke-user\",\"amountCredits\":100_000,"
                    + "\"refId\":\"rv-seed-1\"}"));

    final long before = currentVersion();
    // 欠费用量会保留明细并设置停服状态。
    IngestTestSupport.usage(mvc, ingestRow("rv-u-1", "mk-loop-1", 500_000))
        .andExpect(status().isOk())
        .andExpect(MockMvcResultMatchers.jsonPath("$.skippedInsufficient").value(1));

    // 名单包含该用户全部 key，版本递增一次。
    Assertions.assertEquals(before + 1, suspensions.keyRevocationVersion(), "欠费名单水位递增一次");

    // 重复欠费不再推进版本。
    IngestTestSupport.usage(mvc, ingestRow("rv-u-2", "mk-loop-2", 500_000))
        .andExpect(status().isOk())
        .andExpect(MockMvcResultMatchers.jsonPath("$.skippedInsufficient").value(1));
    Assertions.assertEquals(before + 1, currentVersion(), "幂等置位不得重复 bump 水位");
  }

  @Test
  @Order(3)
  void creditResumesSameTransaction() throws Exception {
    final long before = currentVersion();
    // 入账后恢复服务，key 从名单移除。
    mvc.perform(
            post("/wallet/admin/credit")
                .header(AUTHORIZATION, BEARER + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"subject\":\"sub-revoke-user\",\"amountCredits\":1000000000,"
                        + "\"refId\":\"rv-seed-2\"}"))
        .andExpect(status().isCreated());
    Assertions.assertEquals(before + 1, suspensions.keyRevocationVersion(), "入账解除停服应推进一次水位");
  }

  @Test
  @Order(4)
  void terminalRevokeIdempotentRebindRejected() throws Exception {
    final long before = currentVersion();
    // 首次吊销推进版本。
    mvc.perform(
            post("/admin/keys/mk-loop-1/revoke")
                .header(AUTHORIZATION, BEARER + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"泄露封禁\"}"))
        .andExpect(status().isCreated())
        .andExpect(MockMvcResultMatchers.jsonPath("$.replayed").value(false));
    // 重复吊销不推进版本。
    mvc.perform(
            post("/admin/keys/mk-loop-1/revoke")
                .header(AUTHORIZATION, BEARER + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"泄露封禁\"}"))
        .andExpect(status().isOk())
        .andExpect(MockMvcResultMatchers.jsonPath("$.replayed").value(true));
    Assertions.assertEquals(before + 1, currentVersion(), "重复吊销不得重复 bump 水位");

    // 终态吊销推进水位；消费方改由控制快照统一获取名单。
    Assertions.assertEquals(before + 1, suspensions.keyRevocationVersion(), "终态吊销推进水位");

    // 已吊销 key 不可重绑。
    mvc.perform(
            post("/admin/key-bindings")
                .header(AUTHORIZATION, BEARER + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"keyId\":\"mk-loop-1\",\"subject\":\"sub-revoke-user\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  @Order(5)
  void concurrentRevocationsVersionStrictlyIncreases() throws Exception {
    final long before = currentVersion();
    int threads = 10;
    CountDownLatch latch = new CountDownLatch(1);

    List<CompletableFuture<Void>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      final String key = "mk-conc-" + i;
      futures.add(
          CompletableFuture.runAsync(
              () -> {
                try {
                  latch.await();
                } catch (InterruptedException e) {
                  throw new IllegalStateException("并发等待被中断", e);
                }
                try {
                  mvc.perform(
                          post("/admin/keys/" + key + "/revoke")
                              .header(AUTHORIZATION, BEARER + adminToken)
                              .contentType(MediaType.APPLICATION_JSON)
                              .content("{\"reason\":\"并发吊销\"}"))
                      .andExpect(status().isCreated());
                } catch (Exception e) {
                  throw new IllegalStateException("并发吊销请求失败", e);
                }
              }));
    }
    latch.countDown();
    CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();

    long version = suspensions.keyRevocationVersion();
    Assertions.assertEquals(before + threads, version, "并发吊销恰各 bump 一次,水位严格递增");
  }

  private static String ingestRow(String id, String keyId, long costCredits) {
    // muniu UsageRow 使用 PascalCase 字段名。
    return """
        {"ID":"%s","RequestID":"r","TenantID":"t1","APIKeyID":"%s",
         "Provider":"deepseek","ModelAlias":"deepseek-chat","UpstreamModel":"deepseek-chat",
         "Stream":true,"Status":"ok","ErrorClass":"","PromptTokens":1,
         "CompletionTokens":1,"ReasoningTokens":0,"CachedTokens":0,
         "VisionTokens":0,"Estimated":false,
         "CostCredits":%d,"Currency":"CNY","LatencyFirstTokenMs":1,
         "LatencyTotalMs":1,"CreatedAt":"2026-09-12T00:00:00Z"}"""
        .formatted(id, keyId, costCredits);
  }
}
