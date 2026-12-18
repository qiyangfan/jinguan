package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.longzhong.jinguan.security.JwtService;
import com.longzhong.jinguan.user.PrincipalEntity;
import com.longzhong.jinguan.user.PrincipalRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 验证旧分散拉取入口已随控制快照统一收口退役。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMetrics
@AutoConfigureRestTestClient
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-legacy-reset;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=validate",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
    })
class LegacyControlIngressResetTest {

  @Autowired RestTestClient rest;

  @Autowired PrincipalRepository principals;
  @Autowired JwtService tokenIssuer;

  private String adminToken() {
    PrincipalEntity admin =
        principals.save(PrincipalEntity.jit("sub-legacy-reset", "legacy-reset-admin"));
    admin.syncRole("ADMIN");
    principals.save(admin);
    return tokenIssuer.issueAccess(admin.getSubject(), admin.getUsername(), admin.getRole());
  }

  @Test
  @SuppressWarnings("PMD.UnitTestShouldIncludeAssert")
  void legacyAnonymousIngressEndpointsAreRetired() {
    String authorization = "Bearer " + adminToken();
    for (String path :
        new String[] {
          "/control/v1/pricing", "/control/v1/key-revocations", "/control/v1/topology"
        }) {
      rest.get()
          .uri(path)
          .header("Authorization", authorization)
          .exchange()
          .expectStatus()
          .isNotFound();
      rest.get().uri(path).exchange().expectStatus().isForbidden();
    }
  }

  @Test
  void legacyPullActivityMetricIsRetired() {
    String body =
        rest.get()
            .uri("/actuator/prometheus")
            .exchange()
            .expectStatus()
            .is2xxSuccessful()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    assertTrue(body != null && body.contains("jinguan_ingest_rows_total"), "基线指标必须可读");
    assertFalse(body.contains("jinguan_control_pull_total"), "旧拉取活性序列必须退役");
  }
}
