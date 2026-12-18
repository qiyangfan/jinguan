package com.longzhong.jinguan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 目录吊销演练(silc 2.2 的锦官侧):muniu-control 在目录中被禁用后, 即使 Keycloak 侧 client 仍合法、token 刚签发,调用也必须 401
 * 且不得换取身份。 用 muniu-control 而非 fujie-control:fujie 的 realm 状态归 ManagedServiceIdentityIntegrationTest
 * 独占。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-directory-revoked;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
      "jinguan.service-auth.clients.muniu-control.disabled=true",
    })
// 断言集中于 MockMvc .andExpect 链。
@SuppressWarnings("PMD.UnitTestShouldIncludeAssert")
class DirectoryDisabledRevocationIntegrationTest {

  @Autowired MockMvc mockMvc;

  @DynamicPropertySource
  static void keycloak(DynamicPropertyRegistry registry) {
    registry.add("jinguan.service-auth.mode", () -> "managed");
    registry.add("jinguan.service-auth.managed.issuer", KeycloakContainerSupport::issuer);
    registry.add("jinguan.service-auth.managed.jwk-set-uri", KeycloakContainerSupport::jwksUri);
  }

  @Test
  void revokedDirectoryEntryRejectsFreshValidToken() throws Exception {
    String muniuToken =
        KeycloakContainerSupport.accessTokenOf(
            KeycloakContainerSupport.clientCredentialsToken(
                KeycloakContainerSupport.MUNIU_CLIENT, KeycloakContainerSupport.MUNIU_SECRET));
    mockMvc
        .perform(
            post("/control/v1/registry/register")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + muniuToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"serviceId":"muniu","instanceId":"muniu-revoked-0","environment":"local",
                     "version":"1.0.0","capabilities":["llm.chat"]}
                    """))
        .andExpect(status().isUnauthorized());
  }
}
