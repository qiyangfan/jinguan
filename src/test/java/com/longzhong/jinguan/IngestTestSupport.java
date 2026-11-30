package com.longzhong.jinguan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 计量上报测试夹具：local pre-shared 服务身份 + muniu source 信封。 */
@SuppressWarnings("PMD.AvoidUsingHardCodedIP") // local pre-shared 仅回环
public final class IngestTestSupport {

  public static final String SERVICE_TOKEN = "test-service-token";
  public static final String SERVICE_ID = "muniu";
  public static final String REMOTE_ADDR = "127.0.0.1";

  private IngestTestSupport() {}

  public static ResultActions usage(MockMvc mvc, String rowsJson) throws Exception {
    return requestUsage(mvc, SERVICE_TOKEN, SERVICE_ID, rowsJson, SERVICE_ID, 1);
  }

  public static ResultActions usageWithToken(MockMvc mvc, String token, String rowsJson)
      throws Exception {
    return requestUsage(mvc, token, SERVICE_ID, rowsJson, SERVICE_ID, 1);
  }

  public static ResultActions usageWithSource(
      MockMvc mvc, String serviceId, String source, String rowsJson) throws Exception {
    return requestUsage(mvc, SERVICE_TOKEN, serviceId, rowsJson, source, 1);
  }

  public static ResultActions usageWithSchemaVersion(MockMvc mvc, int version, String rowsJson)
      throws Exception {
    return requestUsage(mvc, SERVICE_TOKEN, SERVICE_ID, rowsJson, SERVICE_ID, version);
  }

  private static ResultActions requestUsage(
      MockMvc mvc,
      String token,
      String serviceId,
      String rowsJson,
      String source,
      int schemaVersion)
      throws Exception {
    MockHttpServletRequestBuilder builder =
        post("/ingest/usage")
            .contentType(MediaType.APPLICATION_JSON)
            .header("X-Service-Id", serviceId)
            .content(
                "{\"source\":\""
                    + source
                    + "\",\"schema_version\":"
                    + schemaVersion
                    + ",\"rows\":["
                    + rowsJson
                    + "]}")
            .with(
                request -> {
                  request.setRemoteAddr(REMOTE_ADDR);
                  return request;
                });
    if (token != null) {
      builder.header("Authorization", "Bearer " + token);
    }
    return mvc.perform(builder);
  }
}
