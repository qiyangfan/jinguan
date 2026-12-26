package com.longzhong.jinguan.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.longzhong.jinguan.command.CommandActionCatalog;
import com.longzhong.jinguan.ingest.KeyRevocationQueryService;
import com.longzhong.jinguan.ingest.UsageEventService;
import com.longzhong.jinguan.pricing.PricingService;
import com.longzhong.jinguan.registry.ServiceRegistryService;
import com.longzhong.jinguan.snapshot.ControlSnapshot;
import com.longzhong.jinguan.topology.TopologyService;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;

/** X-01 契约 harness(类型层):action 注册版本、DTO 字段对齐与未知 action 负向。 */
class ControlContractTypesTest {

  private static final Path ROOT = Path.of("src/main/resources/contracts/control-plane");
  private static final String PROPERTIES = "properties";
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final tools.jackson.databind.ObjectMapper JACKSON3 =
      new tools.jackson.databind.ObjectMapper();

  @Test
  void commandActionCatalogRegistersEverySchemaWithVersions() throws Exception {
    CommandActionCatalog catalog = new CommandActionCatalog();
    Set<String> expected = new TreeSet<>();
    try (Stream<Path> paths = Files.walk(ROOT.resolve("command-actions"))) {
      for (Path path : paths.filter(p -> p.toString().endsWith(".schema.json")).toList()) {
        JsonNode root = MAPPER.readTree(Files.readString(path));
        expected.add(root.path("x-action").asText() + "@" + root.path("x-version").asInt());
      }
    }
    assertEquals(expected, catalog.registered(), "action 注册表必须覆盖全部 schema 且版本独立");
  }

  @Test
  void unknownActionAndParamsAreRejectedBeforePersistence() {
    CommandActionCatalog catalog = new CommandActionCatalog();
    assertThrows(
        IllegalArgumentException.class,
        () -> catalog.validate("drop_everything", 1, null),
        "未知 action 必须拒绝");
    assertThrows(
        IllegalArgumentException.class,
        () -> catalog.validate("reindex", 9, null),
        "未知 action 版本必须拒绝");
    ObjectNode params = JACKSON3.createObjectNode();
    params.put("target", "everything");
    assertThrows(
        IllegalArgumentException.class,
        () -> catalog.validate("reindex", 1, params),
        "schema 外参数值必须拒绝");
  }

  @Test
  void snapshotDtoFieldsMatchContractSchema() throws Exception {
    JsonNode snapshot = MAPPER.readTree(Files.readString(ROOT.resolve("snapshot.schema.json")));
    Set<String> fields = new HashSet<>();
    for (RecordComponent component : ControlSnapshot.class.getRecordComponents()) {
      JsonProperty property = component.getAccessor().getAnnotation(JsonProperty.class);
      fields.add(property == null ? component.getName() : property.value());
    }
    assertEquals(snapshot.path("required").size(), fields.size(), "快照 DTO 字段必须与契约一致");
    for (JsonNode required : snapshot.path("required")) {
      assertTrue(fields.contains(required.asText()), "快照 DTO 缺少字段 " + required);
    }
  }

  @Test
  void registrationDtoFieldsAreCoveredAndContainNoEndpoint() throws Exception {
    JsonNode registration =
        MAPPER.readTree(Files.readString(ROOT.resolve("service-registration.schema.json")));
    assertFieldsCovered(
        registration.path(PROPERTIES), ServiceRegistryService.RegisterRequest.class, "注册");
    assertFalse(registration.path(PROPERTIES).has("endpoint"), "注册契约不得包含 endpoint");

    JsonNode usage = MAPPER.readTree(Files.readString(ROOT.resolve("usage-events.schema.json")));
    assertFieldsCovered(
        usage.at("/properties/events/items/properties"), UsageEventService.EventInput.class, "用量");
  }

  /** 三根管子(价目下发/拓扑下发/吊销拉取)的 DTO 字段必须有 schema 单源,防止单边漂移。 */
  @Test
  void crossRepoPipelineDtoFieldsMatchContractSchemas() throws Exception {
    JsonNode pricing = MAPPER.readTree(Files.readString(ROOT.resolve("pricing-view.schema.json")));
    JsonNode pricingItem = pricing.at("/properties/pricing/items/properties");
    assertFieldsCovered(pricingItem, PricingService.PricingView.class, "价目下发");
    assertFieldsCovered(
        pricingItem.at("/time_windows/items/properties"), PricingService.TimeWindow.class, "时段窗口");
    assertTopologyFieldsCovered();
    assertFieldsCovered(
        MAPPER
            .readTree(Files.readString(ROOT.resolve("key-revocations.schema.json")))
            .path(PROPERTIES),
        KeyRevocationQueryService.Snapshot.class,
        "吊销名单");
  }

  /** 拓扑契约逐层切片断言;单独成方法以控制单测断言数。 */
  private static void assertTopologyFieldsCovered() throws Exception {
    JsonNode topology =
        MAPPER.readTree(Files.readString(ROOT.resolve("topology-payload.schema.json")));
    JsonNode topologyProps = topology.path(PROPERTIES);
    assertFieldsCovered(topologyProps, TopologyService.TopologyPayload.class, "拓扑下发");
    assertFieldsCovered(
        topologyProps.at("/providers/items/properties"), TopologyService.ProviderDef.class, "供应商");
    assertFieldsCovered(
        topologyProps.at("/providers/items/properties/keys/items/properties"),
        TopologyService.KeyRef.class,
        "密钥引用");
    assertFieldsCovered(
        topologyProps.at("/model_routes/additionalProperties/items/properties"),
        TopologyService.RouteCandidate.class,
        "路由候选");
    assertFieldsCovered(
        topologyProps.at("/models/items/properties"), TopologyService.CapabilityDef.class, "能力目录");
  }

  /** 断言 schema 节点覆盖 DTO 全部字段(JSON 映射名);单独成方法以满足 PMD 断言数/复杂度限制。 */
  private static void assertFieldsCovered(JsonNode schemaProperties, Class<?> dto, String label) {
    for (RecordComponent component : dto.getRecordComponents()) {
      String name = jsonName(component);
      assertTrue(schemaProperties.has(name), label + " DTO 字段未入契约: " + name);
    }
  }

  private static String jsonName(RecordComponent component) {
    JsonProperty property = component.getAccessor().getAnnotation(JsonProperty.class);
    return property == null ? component.getName() : property.value();
  }
}
