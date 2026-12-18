package com.longzhong.jinguan;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.locks.ReentrantLock;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 测试 JVM 共享一个 Keycloak 容器(与 PostgresContainerSupport 相同的 Podman 锁模式)。 官方 keycloak 模块自
 * testcontainers 1.20 起移除,这里用 GenericContainer + start-dev --import-realm 等价搭建。 realm 由
 * src/test/resources/keycloak/jinguan-it-realm.json 固定导入; fujie-control 的 realm 侧状态(secret
 * 轮换/禁用)只允许 ManagedServiceIdentityIntegrationTest 修改, 其他类用 muniu-control 等未触碰的 client,保证类间状态独立。
 */
final class KeycloakContainerSupport {

  static final String REALM = "jinguan";
  static final String FUJIE_CLIENT = "fujie-control";
  static final String FUJIE_SECRET = "fujie-control-it-secret";
  static final String FUJIE_ROTATED_SECRET = "fujie-control-it-rotated";
  static final String MUNIU_CLIENT = "muniu-control";
  static final String MUNIU_SECRET = "muniu-control-it-secret";
  static final String KONGMING_CLIENT = "kongming-control";
  static final String KONGMING_SECRET = "kongming-control-it-secret";

  private static final String ADMIN_USER = "kc-it-admin";
  private static final String ADMIN_PASSWORD = "kc-it-admin-password";
  private static final int KC_PORT = 8080;
  static final int STATUS_OK = 200;
  private static final int KCADM_ATTEMPTS = 3;

  private static final GenericContainer<?> KEYCLOAK =
      new GenericContainer<>("quay.io/keycloak/keycloak:26.3")
          .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN_USER)
          .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
          .withCommand("start-dev --import-realm")
          .withExposedPorts(KC_PORT)
          .withCopyFileToContainer(
              // Keycloak 26 要求导入文件名必须为 <realm>-realm.json。
              MountableFile.forClasspathResource("keycloak/jinguan-it-realm.json"),
              "/opt/keycloak/data/import/jinguan-realm.json")
          .waitingFor(
              Wait.forHttp("/realms/" + REALM)
                  .forPort(KC_PORT)
                  .withStartupTimeout(Duration.ofMinutes(3)));
  private static final ReentrantLock LOCK = new ReentrantLock();
  private static final HttpClient HTTP =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static boolean started;

  private KeycloakContainerSupport() {}

  static GenericContainer<?> container() {
    LOCK.lock();
    try {
      if (!started) {
        KEYCLOAK.start();
        started = true;
      }
      return KEYCLOAK;
    } finally {
      LOCK.unlock();
    }
  }

  static String issuer() {
    return baseUrl() + "/realms/" + REALM;
  }

  static String jwksUri() {
    return issuer() + "/protocol/openid-connect/certs";
  }

  /** client_credentials 方式请求 token;返回完整响应体,失败(无效 client/禁用)时断言 error 字段。 */
  static String clientCredentialsToken(String clientId, String secret) throws Exception {
    TokenResponse response = clientCredentialsResponse(clientId, secret);
    if (response.status() != STATUS_OK) {
      throw new IllegalStateException(
          "token 请求失败 HTTP " + response.status() + ": " + response.body());
    }
    return response.body();
  }

  /** 不抛错的 token 请求,供负向断言(旧 secret/被禁用 client)。 */
  static TokenResponse clientCredentialsResponse(String clientId, String secret) throws Exception {
    String form =
        "grant_type=client_credentials&client_id="
            + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
            + "&client_secret="
            + URLEncoder.encode(secret, StandardCharsets.UTF_8);
    HttpRequest request =
        HttpRequest.newBuilder()
            .uri(URI.create(issuer() + "/protocol/openid-connect/token"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();
    HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    return new TokenResponse(response.statusCode(), response.body());
  }

  /** token 端点原始响应:HTTP 状态码与响应体。 */
  record TokenResponse(int status, String body) {}

  static String accessTokenOf(String tokenResponse) {
    return MAPPER.readTree(tokenResponse).path("access_token").asString();
  }

  /** 容器内用 kcadm 执行 realm 管理命令(轮换 secret/禁用 client)。 */
  @SuppressWarnings("PMD.DoNotUseThreads") // 重试退避需要休眠;本类是测试夹具,非 web 容器线程。
  static ExecResult kcadm(String command) throws Exception {
    String script =
        "/opt/keycloak/bin/kcadm.sh config credentials --server http://localhost:"
            + KC_PORT
            + " --realm master --user "
            + ADMIN_USER
            + " --password "
            + ADMIN_PASSWORD
            + " && /opt/keycloak/bin/kcadm.sh "
            + command;
    // Podman API 间歇性 NoHttpResponse(仓内 PostgresContainerSupport 注释同样记载),对 exec 做三次重试。
    Exception last = null;
    for (int attempt = 0; attempt < KCADM_ATTEMPTS; attempt++) {
      try {
        ExecResult result = container().execInContainer("sh", "-c", script);
        if (result.getExitCode() != 0) {
          throw new IllegalStateException("kcadm 失败: " + result.getStderr());
        }
        return result;
      } catch (IllegalStateException e) {
        throw e;
      } catch (Exception e) {
        last = e;
        Thread.sleep(2000L);
      }
    }
    throw last;
  }

  /** realm 内 clientId 对应的内部 UUID。 */
  static String clientUuid(String clientId) throws Exception {
    String json = kcadm("get clients -r " + REALM + " -q clientId=" + clientId).getStdout();
    JsonNode node = MAPPER.readTree(json);
    if (!node.isArray() || node.isEmpty()) {
      throw new IllegalStateException("realm 中找不到 client: " + clientId);
    }
    return node.get(0).path("id").asString();
  }

  private static String baseUrl() {
    return "http://" + container().getHost() + ":" + container().getMappedPort(KC_PORT);
  }
}
