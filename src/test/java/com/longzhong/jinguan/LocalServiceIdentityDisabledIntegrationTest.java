package com.longzhong.jinguan;

import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

/** local 服务身份模式下,目录中全部吊销的服务必须按 401 拒绝。 */
@org.springframework.boot.test.context.SpringBootTest
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-local-disabled;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.service-auth.local-token=test-service-token",
      "jinguan.alerts.operational-token=ops-token",
      "jinguan.control.rate-limit.per-minute=100000",
      "jinguan.service-auth.clients.muniu-control.disabled=true",
      "jinguan.service-auth.clients.jinguan-read-muniu.disabled=true"
    })
@SuppressWarnings(
    "PMD.UnitTestShouldIncludeAssert") // 断言走 ControlTestSupport 的 expectStatus/expectTextContains
class LocalServiceIdentityDisabledIntegrationTest extends ControlTestSupport {

  @Test
  void disabledLocalServiceIsRejectedWithUnauthorized() throws Exception {
    MvcResult result =
        servicePost(
            "muniu",
            "/control/v1/registry/register",
            """
            {"serviceId":"muniu","instanceId":"muniu-disabled-0","environment":"local",
             "version":"1.0.0","capabilities":["llm.chat"]}
            """);
    expectStatus(401, result);
    expectTextContains(result, "服务身份已吊销");
  }
}
