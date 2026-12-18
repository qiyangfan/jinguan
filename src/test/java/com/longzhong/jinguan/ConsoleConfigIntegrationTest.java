package com.longzhong.jinguan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** 租户页跳转配置:ADMIN 可读部署注入的服务管理台地址,匿名拒绝。 */
@SuppressWarnings("PMD.UnitTestShouldIncludeAssert") // 断言集中于 MockMvc .andExpect 链。
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-console-config;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
      "jinguan.console.service-console-url=https://kongming.example.internal/admin",
    })
class ConsoleConfigIntegrationTest extends RefreshTestSupport {

  @Autowired MockMvc mockMvc;

  @Test
  void adminReadsJumpConfigAndAnonymousRejected() throws Exception {
    String adminToken = accessToken("console-admin", "ADMIN");
    mockMvc
        .perform(
            get("/admin/console-config").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.serviceConsoleUrl").value("https://kongming.example.internal/admin"));
    mockMvc.perform(get("/admin/console-config")).andExpect(status().isForbidden());
  }
}
