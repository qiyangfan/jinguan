package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * managed 模式真 Keycloak 演练(silc 1.2/2.1/2.2):realm 内按服务/方向开通最小权限 client, 验证签发→验签→scope
 * 双层校验全链路、越权/未知/篡改拒绝、secret 轮换不停机、 短时 token 到期失效与 realm 禁用后的新 token 拒绝。 本类按序修改 fujie-control 的
 * realm 侧状态(轮换 secret→禁用),其他类请用 muniu-control。
 */
// 断言集中于 MockMvc .andExpect 链与 helper;到期演练依赖轮询线程休眠。
@SuppressWarnings({
  "PMD.UnitTestShouldIncludeAssert",
  "PMD.TooManyStaticImports",
  "PMD.TooManyMethods",
  "PMD.DoNotUseThreads"
})
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-managed-identity;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
    })
class ManagedServiceIdentityIntegrationTest {

  static final String REGISTER_PATH = "/control/v1/registry/register";
  static final String BEARER = "Bearer ";
  static final String FUJIE_SERVICE_ID = "fujie";

  /** realm 导入的短 TTL(accessTokenLifespan=8);演练外的 token 用例都在签发后立即执行。 */
  private static final Duration FUJIE_TTL = Duration.ofSeconds(8);

  @Autowired MockMvc mockMvc;

  @DynamicPropertySource
  static void keycloak(DynamicPropertyRegistry registry) {
    registry.add("jinguan.service-auth.mode", () -> "managed");
    registry.add("jinguan.service-auth.managed.issuer", KeycloakContainerSupport::issuer);
    registry.add("jinguan.service-auth.managed.jwk-set-uri", KeycloakContainerSupport::jwksUri);
  }

  @Test
  @Order(1)
  void enrolledClientWithMinimalScopePassesFullChain() throws Exception {
    // fujie-control 只授 control:register;真 Keycloak 签发 → issuer/JWKS/aud/azp/scope 全链路放行。
    String fujieToken =
        mint(KeycloakContainerSupport.FUJIE_CLIENT, KeycloakContainerSupport.FUJIE_SECRET);
    mockMvc
        .perform(
            post(REGISTER_PATH)
                .header(HttpHeaders.AUTHORIZATION, BEARER + fujieToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(FUJIE_SERVICE_ID, "fujie-0")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.serviceId").value(FUJIE_SERVICE_ID))
        .andExpect(jsonPath("$.health").value("ACTIVE"));

    String kongmingToken =
        mint(KeycloakContainerSupport.KONGMING_CLIENT, KeycloakContainerSupport.KONGMING_SECRET);
    mockMvc
        .perform(
            post(REGISTER_PATH)
                .header(HttpHeaders.AUTHORIZATION, BEARER + kongmingToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("kongming", "kongming-it-0")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.serviceId").value("kongming"));
  }

  @Test
  @Order(2)
  void scopeBeyondEnrollmentIsRejectedWith403() throws Exception {
    String fujieToken =
        mint(KeycloakContainerSupport.FUJIE_CLIENT, KeycloakContainerSupport.FUJIE_SECRET);
    // 目录只授 registry:fujie 请求快照/用量都越权——目录层与 token scope 层双重拒绝。
    mockMvc
        .perform(get("/control/v1/snapshot").header(HttpHeaders.AUTHORIZATION, BEARER + fujieToken))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            post("/ingest/usage")
                .header(HttpHeaders.AUTHORIZATION, BEARER + fujieToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden());
  }

  @Test
  @Order(3)
  void clientOutsideDirectoryIsRejectedWith401() throws Exception {
    // stranger-control 在 realm 内合法、但不在锦官目录:token 有效也不能换到身份。
    String strangerToken = mint("stranger-control", "stranger-control-it-secret");
    mockMvc
        .perform(
            post(REGISTER_PATH)
                .header(HttpHeaders.AUTHORIZATION, BEARER + strangerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("stranger", "stranger-0")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @Order(4)
  void tamperedTokenIsRejectedWith401() throws Exception {
    String fujieToken =
        mint(KeycloakContainerSupport.FUJIE_CLIENT, KeycloakContainerSupport.FUJIE_SECRET);
    // 翻签名首字符:末位 base64url 字符可能只编码填充位,翻它不保证字节变化;首字符必改变字节 0。
    // 翻转值必须按被替换位自身取反,否则与原字符撞车时篡改退化为空操作,签名未变会被放行。
    String[] parts = fujieToken.split("\\.");
    char flipped = parts[2].charAt(0) == 'A' ? 'B' : 'A';
    String tampered = parts[0] + "." + parts[1] + "." + flipped + parts[2].substring(1);
    assertNotEquals(fujieToken, tampered);
    mockMvc
        .perform(
            post(REGISTER_PATH)
                .header(HttpHeaders.AUTHORIZATION, BEARER + tampered)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(FUJIE_SERVICE_ID, "fujie-tampered")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @Order(5)
  void secretRotationKeepsServiceOnline() throws Exception {
    final String oldSecret = KeycloakContainerSupport.FUJIE_SECRET;
    final String oldToken = mint(KeycloakContainerSupport.FUJIE_CLIENT, oldSecret);

    KeycloakContainerSupport.kcadm(
        "update clients/"
            + KeycloakContainerSupport.clientUuid(KeycloakContainerSupport.FUJIE_CLIENT)
            + " -r "
            + KeycloakContainerSupport.REALM
            + " -s secret="
            + KeycloakContainerSupport.FUJIE_ROTATED_SECRET);

    // 旧 secret 立即不能再签发新 token。
    KeycloakContainerSupport.TokenResponse stale =
        KeycloakContainerSupport.clientCredentialsResponse(
            KeycloakContainerSupport.FUJIE_CLIENT, oldSecret);
    assertNotEquals(KeycloakContainerSupport.STATUS_OK, stale.status(), "旧 secret 仍能签发 token");
    assertTrue(stale.body().contains("error"), "旧 secret 应返回 OAuth 错误: " + stale.body());

    // 新 secret 正常签发;旧 token 在自然到期前仍被接受——轮换期间服务不停机。
    String newToken =
        mint(KeycloakContainerSupport.FUJIE_CLIENT, KeycloakContainerSupport.FUJIE_ROTATED_SECRET);
    assertNotEquals(oldToken, newToken);
    registerOk("fujie-rot-new", newToken);
    registerOk("fujie-rot-old", oldToken);
  }

  @Test
  @Order(6)
  void shortLivedTokenDiesAtExpiry() throws Exception {
    String staleToken =
        mint(KeycloakContainerSupport.FUJIE_CLIENT, KeycloakContainerSupport.FUJIE_ROTATED_SECRET);
    // 验签器默认时钟偏差 60 秒(JwtTimestampValidator),过期判定落在 TTL+偏差窗口内。
    Instant deadline = Instant.now().plus(FUJIE_TTL).plusSeconds(95);
    boolean rejected = false;
    while (Instant.now().isBefore(deadline)) {
      MvcResult result = register(staleToken, "fujie-expiry-probe");
      if (result.getResponse().getStatus() == HttpStatus.UNAUTHORIZED.value()) {
        rejected = true;
        break;
      }
      Thread.sleep(5000);
    }
    assertTrue(rejected, "短时 token 未在 TTL+时钟偏差窗口内失效");
  }

  @Test
  @Order(7)
  void realmDisableBlocksNewTokensOnlyForTargetClient() throws Exception {
    KeycloakContainerSupport.kcadm(
        "update clients/"
            + KeycloakContainerSupport.clientUuid(KeycloakContainerSupport.FUJIE_CLIENT)
            + " -r "
            + KeycloakContainerSupport.REALM
            + " -s enabled=false");

    KeycloakContainerSupport.TokenResponse fujie =
        KeycloakContainerSupport.clientCredentialsResponse(
            KeycloakContainerSupport.FUJIE_CLIENT, KeycloakContainerSupport.FUJIE_ROTATED_SECRET);
    assertNotEquals(KeycloakContainerSupport.STATUS_OK, fujie.status(), "被禁用 client 仍能签发 token");
    assertTrue(fujie.body().contains("error"), "禁用 client 应返回 OAuth 错误: " + fujie.body());

    // 禁用只作用于目标 client,其他服务身份不受牵连。
    String kongmingToken =
        mint(KeycloakContainerSupport.KONGMING_CLIENT, KeycloakContainerSupport.KONGMING_SECRET);
    MvcResult kongming =
        mockMvc
            .perform(
                post(REGISTER_PATH)
                    .header(HttpHeaders.AUTHORIZATION, BEARER + kongmingToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(registerBody("kongming", "kongming-after-disable")))
            .andReturn();
    assertEquals(200, kongming.getResponse().getStatus(), "kongming 注册应不受 fujie 禁用牵连");
  }

  /** client_credentials 换取 access token;失败直接抛错。 */
  private String mint(String clientId, String secret) throws Exception {
    return KeycloakContainerSupport.accessTokenOf(
        KeycloakContainerSupport.clientCredentialsToken(clientId, secret));
  }

  private void registerOk(String instanceId, String token) throws Exception {
    MvcResult result = register(token, instanceId);
    assertEquals(
        KeycloakContainerSupport.STATUS_OK,
        result.getResponse().getStatus(),
        "注册应成功: " + result.getResponse().getContentAsString());
  }

  private MvcResult register(String token, String instanceId) throws Exception {
    return mockMvc
        .perform(
            post(REGISTER_PATH)
                .header(HttpHeaders.AUTHORIZATION, BEARER + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(FUJIE_SERVICE_ID, instanceId)))
        .andReturn();
  }

  private String registerBody(String serviceId, String instanceId) {
    // 拼接而非格式串:text block 带换行的 formatted 会触发 SpotBugs VA_FORMAT_STRING_USES_NEWLINE。
    return "{\"serviceId\":\""
        + serviceId
        + "\",\"instanceId\":\""
        + instanceId
        + "\",\"environment\":\"local\",\"version\":\"1.0.0\",\"capabilities\":[\"bot.basic\"]}";
  }
}
