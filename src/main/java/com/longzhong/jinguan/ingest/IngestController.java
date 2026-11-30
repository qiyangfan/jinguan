package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.common.ForbiddenException;
import com.longzhong.jinguan.common.StrictJson;
import com.longzhong.jinguan.serviceidentity.ServiceAuthService;
import com.longzhong.jinguan.serviceidentity.ServicePrincipal;
import com.longzhong.jinguan.serviceidentity.ServiceScopes;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 计量接收端点:muniu UsageRow 批量上报;服务身份 + source 信封。 */
@RestController
public class IngestController {

  /** 计费行来源:LLM 计费只由 muniu 上报,直连调用只能走事件 lane。 */
  static final String SOURCE_MUNIU = "muniu";

  private static final Set<String> ENVELOPE_FIELDS = Set.of("source", "schema_version", "rows");
  private static final int SCHEMA_VERSION = 1;

  private final IngestService ingest;
  private final ServiceAuthService serviceAuth;
  private final ObjectMapper mapper;

  public IngestController(
      IngestService ingest, ServiceAuthService serviceAuth, ObjectMapper mapper) {
    this.ingest = ingest;
    this.serviceAuth = serviceAuth;
    this.mapper = mapper;
  }

  @PostMapping("/ingest/usage")
  public IngestService.IngestResult accept(HttpServletRequest http, @RequestBody JsonNode body) {
    ServicePrincipal principal = serviceAuth.authenticate(http, ServiceScopes.USAGE);
    requireOwnSource(body, principal);
    requireSchemaVersion(body);
    return ingest.accept(parseRows(body));
  }

  private static void requireOwnSource(JsonNode body, ServicePrincipal principal) {
    StrictJson.requireOnly(body, ENVELOPE_FIELDS);
    String source = StrictJson.requireText(body, "source");
    if (!SOURCE_MUNIU.equals(source) || !SOURCE_MUNIU.equals(principal.serviceId())) {
      throw new ForbiddenException("用量行仅允许 muniu 上报");
    }
  }

  private static void requireSchemaVersion(JsonNode body) {
    JsonNode version = body.path("schema_version");
    if (!version.isIntegralNumber()
        || !version.canConvertToInt()
        || version.asInt() != SCHEMA_VERSION) {
      throw new IllegalArgumentException("schema_version 必须为 " + SCHEMA_VERSION);
    }
  }

  private List<IngestUsageRow> parseRows(JsonNode body) {
    JsonNode rows = body.path("rows");
    if (!rows.isArray()) {
      throw new IllegalArgumentException("rows 必须是数组");
    }
    List<IngestUsageRow> parsed = new ArrayList<>();
    rows.forEach(
        element -> {
          StrictJson.requireOnly(element, IngestUsageRow.FIELDS);
          try {
            parsed.add(mapper.treeToValue(element, IngestUsageRow.class));
          } catch (JacksonException e) {
            throw new IllegalArgumentException("用量行格式非法", e);
          }
        });
    return parsed;
  }
}
