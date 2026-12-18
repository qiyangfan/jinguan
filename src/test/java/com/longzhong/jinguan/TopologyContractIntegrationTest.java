package com.longzhong.jinguan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 验证拓扑三件套契约(字段形态/权重归一/内容寻址 ETag/引用完整校验)。 数据面读取已并入统一控制快照(snapshot 节),匿名整包拉取端点按 greenfield 重置删除;
 * 本类经管理端 GET/PUT 钉住拓扑负载与 ETag 语义,快照组装(SnapshotService)复用同一 TopologyService。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-topology-contract;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
    })
// 断言集中于 MockMvc .andExpect 链。
@SuppressWarnings("PMD.UnitTestShouldIncludeAssert")
class TopologyContractIntegrationTest extends RefreshTestSupport {

  static final String AUTHORIZATION = "Authorization";
  static final String BEARER = "Bearer ";
  static final String PROVIDER_DEEPSEEK = "deepseek";
  static final String TOPOLOGY_ADMIN_PATH = "/admin/topology";

  /** 构造有效拓扑负载。 */
  static final String VALID_PAYLOAD =
      """
      {
        "providers":[{"name":"deepseek","adapter":"deepseek","base_url":"https://api.deepseek.com/v1",
          "keys":[{"env":"DEEPSEEK_API_KEY_1","weight":30},{"env":"DEEPSEEK_API_KEY_2","weight":0}],
          "weight":70,"priority":0}],
        "model_routes":{"deepseek-chat":[{"provider":"deepseek",
          "model":"deepseek-v4-flash","priority":0,"weight":0}]},
        "models":[{"provider":"deepseek","model":"deepseek-v4-flash",
        "drop_params":["temperature"],"thinking_lock":true,"max_output_tokens":8192}]
      }
      """;

  /** 增加供应商和路由，用于验证内容变化会更新 ETag。 */
  static final String GROWN_PAYLOAD =
      """
      {
        "providers":[{"name":"deepseek","adapter":"deepseek","base_url":"https://api.deepseek.com/v1",
          "keys":[{"env":"DEEPSEEK_API_KEY_1","weight":30},{"env":"DEEPSEEK_API_KEY_2","weight":0}],
          "weight":70,"priority":0},
         {"name":"glm","adapter":"openai","base_url":"https://open.bigmodel.cn/api/paas/v4",
          "keys":[{"env":"GLM_API_KEY_1","weight":1}],"weight":30,"priority":1}],
        "model_routes":{
          "deepseek-chat":[{"provider":"deepseek","model":"deepseek-v4-flash",
          "priority":0,"weight":0}],
          "glm-4":[{"provider":"glm","model":"glm-4.7","priority":1,"weight":0}]},
        "models":[{"provider":"deepseek","model":"deepseek-v4-flash",
        "drop_params":["temperature"],"thinking_lock":true,"max_output_tokens":8192}]
      }
      """;

  /** 引用未定义供应商的拓扑负载。 */
  static final String DANGLING_PAYLOAD =
      """
      {
        "providers":[{"name":"deepseek","adapter":"deepseek","base_url":"https://api.deepseek.com/v1",
          "keys":[{"env":"DEEPSEEK_API_KEY_1","weight":1}],"weight":70,"priority":0}],
        "model_routes":{"deepseek-chat":[{"provider":"ghost",
          "model":"whatever","priority":0,"weight":0}]},
        "models":[]
      }
      """;

  @Autowired MockMvc mvc;

  String adminToken;
  String userToken;
  String etagAfterPut;
  String etagOfGrown;

  private String loginAs(String username) {
    return accessToken(username, username.contains("admin") ? "ADMIN" : "USER");
  }

  private MvcResult putTopology(String token, String payload) throws Exception {
    return mvc.perform(
            put(TOPOLOGY_ADMIN_PATH)
                .header(AUTHORIZATION, BEARER + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
        .andReturn();
  }

  @Test
  @Order(1)
  void firstUserBecomesAdmin() throws Exception {
    adminToken = loginAs("topo-admin");
    userToken = loginAs("topo-user");
    Assertions.assertNotEquals(adminToken, userToken, "两名用户 token 不得相同");
  }

  @Test
  @Order(2)
  void emptyStateReturns200WithEmptyPayload() throws Exception {
    mvc.perform(get(TOPOLOGY_ADMIN_PATH).header(AUTHORIZATION, BEARER + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.providers").isEmpty())
        .andExpect(jsonPath("$.model_routes").isEmpty())
        .andExpect(jsonPath("$.models").isEmpty());
  }

  @Test
  @Order(3)
  void adminPutRequiresRole() throws Exception {
    // 普通用户不能替换拓扑。
    MvcResult byUser = putTopology(userToken, VALID_PAYLOAD);
    Assertions.assertEquals(403, byUser.getResponse().getStatus(), "普通用户替换拓扑应 403");
    // 无凭证不能替换拓扑。
    MvcResult noToken =
        mvc.perform(
                put(TOPOLOGY_ADMIN_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_PAYLOAD))
            .andReturn();
    Assertions.assertEquals(403, noToken.getResponse().getStatus(), "匿名替换拓扑应 403");
  }

  @Test
  @Order(4)
  void putValidPayloadThenContractFieldsAlignMuniu() throws Exception {
    MvcResult put = putTopology(adminToken, VALID_PAYLOAD);
    Assertions.assertEquals(
        200, put.getResponse().getStatus(), "PUT 应成功: " + put.getResponse().getErrorMessage());
    etagAfterPut = put.getResponse().getHeader(HttpHeaders.ETAG);
    Assertions.assertNotNull(etagAfterPut, "PUT 响应必须带 ETag");

    mvc.perform(get(TOPOLOGY_ADMIN_PATH).header(AUTHORIZATION, BEARER + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.providers[0].name").value(PROVIDER_DEEPSEEK))
        .andExpect(jsonPath("$.providers[0].adapter").value(PROVIDER_DEEPSEEK))
        .andExpect(jsonPath("$.providers[0].base_url").value("https://api.deepseek.com/v1"))
        .andExpect(jsonPath("$.providers[0].keys[0].env").value("DEEPSEEK_API_KEY_1"))
        // 非正 key 权重下发时归一为 1。
        .andExpect(jsonPath("$.providers[0].keys[1].weight").value(1))
        .andExpect(jsonPath("$.providers[0].weight").value(70))
        .andExpect(jsonPath("$.model_routes['deepseek-chat'][0].provider").value(PROVIDER_DEEPSEEK))
        .andExpect(jsonPath("$.model_routes['deepseek-chat'][0].model").value("deepseek-v4-flash"))
        .andExpect(jsonPath("$.models[0].provider").value(PROVIDER_DEEPSEEK))
        .andExpect(jsonPath("$.models[0].drop_params[0]").value("temperature"))
        .andExpect(jsonPath("$.models[0].thinking_lock").value(true))
        .andExpect(jsonPath("$.models[0].max_output_tokens").value(8192));
  }

  @Test
  @Order(5)
  void replaySameContentKeepsEtag() throws Exception {
    MvcResult result = putTopology(adminToken, VALID_PAYLOAD);
    Assertions.assertEquals(200, result.getResponse().getStatus(), "相同内容重放应 200");
    Assertions.assertEquals(
        etagAfterPut,
        result.getResponse().getHeader(HttpHeaders.ETAG),
        "内容寻址 ETag:相同内容重放不变,快照消费者条件请求自然短路");
  }

  @Test
  @Order(6)
  void changedContentRotatesEtag() throws Exception {
    MvcResult result = putTopology(adminToken, GROWN_PAYLOAD);
    Assertions.assertEquals(200, result.getResponse().getStatus(), "变更内容 PUT 应 200");
    etagOfGrown = result.getResponse().getHeader(HttpHeaders.ETAG);
    Assertions.assertNotEquals(etagAfterPut, etagOfGrown, "内容变更 ETag 必须轮换");
  }

  @Test
  @Order(7)
  void danglingProviderReferenceRejectedAndOldTopologyIntact() throws Exception {
    MvcResult rejected = putTopology(adminToken, DANGLING_PAYLOAD);
    Assertions.assertEquals(400, rejected.getResponse().getStatus(), "悬空引用必须 400");
    // 校验失败后原拓扑未变。
    mvc.perform(get(TOPOLOGY_ADMIN_PATH).header(AUTHORIZATION, BEARER + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.providers.length()").value(2))
        .andExpect(jsonPath("$.model_routes['glm-4'][0].model").value("glm-4.7"));
  }
}
