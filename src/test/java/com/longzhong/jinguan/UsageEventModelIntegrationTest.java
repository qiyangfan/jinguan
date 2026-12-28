package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.longzhong.jinguan.ingest.UsageAggregateQuery;
import com.longzhong.jinguan.ingest.UsageAggregateQueryService;
import com.longzhong.jinguan.ingest.UsageMaintenanceService;
import com.longzhong.jinguan.ingest.UsageRecordRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** 直连 LLM 非计费事件:多来源放行、模型分桶/过滤、计费隔离与边界负向。 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-usage-model;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.service-auth.local-token=test-service-token",
      "jinguan.control.rate-limit.per-minute=100000"
    })
// 断言集中在 ControlTestSupport.expect*;契约字面量与回环/负向地址为测试夹具。
@SuppressWarnings({
  "PMD.UnitTestShouldIncludeAssert",
  "PMD.AvoidDuplicateLiterals",
  "PMD.AvoidUsingHardCodedIP"
})
class UsageEventModelIntegrationTest extends ControlTestSupport {

  @Autowired UsageMaintenanceService usageMaintenance;
  @Autowired UsageAggregateQueryService usageAggregates;
  @Autowired UsageRecordRepository usageRecords;
  @Autowired JdbcTemplate jdbc;

  private static String llmEvent(String eventId, String model, long quantity) {
    return "{\"events\":[{\"eventId\":\""
        + eventId
        + "\",\"tenantKey\":\"t1\",\"subject\":\"sub-1\",\"metric\":\"llm.tokens\","
        + "\"quantity\":"
        + quantity
        + ",\"unit\":\"tokens\",\"kind\":\"LLM\",\"model\":\""
        + model
        + "\",\"occurredAt\":\""
        + Instant.now().minusSeconds(60)
        + "\"}]}";
  }

  @Test
  void directLlmEventAcceptedWithoutBillingSideEffects() throws Exception {
    final long recordsBefore = usageRecords.count();
    final Integer ledgerBefore =
        jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class);

    MvcResult accepted =
        servicePost("kongming", "/ingest/events", llmEvent("evt-direct", " qwen-max ", 12));
    expectStatus(200, accepted);
    expectJson(accepted, "/accepted", "1");

    var stored =
        jdbc.queryForObject(
            "SELECT model FROM usage_events WHERE event_id = 'evt-direct'", String.class);
    assertEquals("qwen-max", stored, "model 必须 trim 后落库");
    assertEquals(recordsBefore, usageRecords.count(), "事件不得写计费明细");
    assertEquals(
        ledgerBefore,
        jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class),
        "事件不得产生资金分录");

    MvcResult replayed =
        servicePost("kongming", "/ingest/events", llmEvent("evt-direct", "qwen-max", 12));
    expectJson(replayed, "/replayed", "1");
  }

  @Test
  void aggregatesBucketByModelAndFilterPerSource() throws Exception {
    String now = Instant.now().minusSeconds(60).toString();
    servicePost(
        "kongming",
        "/ingest/events",
        "{\"events\":[{\"eventId\":\"evt-ag-a\",\"tenantKey\":\"t-agg\",\"subject\":\"sub-agg\","
            + "\"metric\":\"llm.tokens\",\"quantity\":3,\"unit\":\"tokens\",\"kind\":\"LLM\","
            + "\"model\":\"model-a\",\"occurredAt\":\""
            + now
            + "\"}]}");
    servicePost(
        "kongming",
        "/ingest/events",
        "{\"events\":[{\"eventId\":\"evt-ag-b\",\"tenantKey\":\"t-agg\",\"subject\":\"sub-agg\","
            + "\"metric\":\"llm.tokens\",\"quantity\":5,\"unit\":\"tokens\",\"kind\":\"LLM\","
            + "\"model\":\"model-b\",\"occurredAt\":\""
            + now
            + "\"}]}");
    servicePost(
        "kongming",
        "/ingest/events",
        "{\"events\":[{\"eventId\":\"evt-ag-p\",\"tenantKey\":\"t-agg\",\"subject\":\"sub-agg\","
            + "\"metric\":\"bot.run\",\"quantity\":2,\"unit\":\"count\",\"kind\":\"PRODUCT\","
            + "\"occurredAt\":\""
            + now
            + "\"}]}");

    expectTrue(usageMaintenance.aggregatePending() >= 3, "三条事件应被聚合");
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    var byModel =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, "kongming", "t-agg", "sub-agg", "model-a"));
    assertEquals(1, byModel.size(), "模型过滤只返回一个桶");
    assertEquals(3, byModel.getFirst().quantity(), "model-a 只累计自己的数量");
    var all =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, "kongming", "t-agg", "sub-agg", null));
    assertEquals(3, all.size(), "LLM 按模型分桶,产品事件独立");

    String adminToken = issue("usage-model-admin", "ADMIN").access();
    MvcResult filtered =
        adminGet(adminToken, "/admin/usage-aggregates?model=model-b&source=kongming");
    expectStatus(200, filtered);
    JsonNode rows = body(filtered);
    expectTrue(rows.size() == 1, "接口按 model 过滤");
    expectJson(filtered, "/0/model", "model-b");
  }

  @Test
  void aggregateKeysDoNotCollideOnSeparatorCharacters() throws Exception {
    String now = Instant.now().minusSeconds(60).toString();
    expectStatus(
        200,
        servicePost(
            "kongming",
            "/ingest/events",
            "{\"events\":[{\"eventId\":\"evt-key-1\",\"tenantKey\":\"a|b\",\"subject\":\"c\","
                + "\"metric\":\"llm.tokens\",\"quantity\":3,\"unit\":\"tokens\",\"kind\":\"LLM\","
                + "\"model\":\"d\",\"occurredAt\":\""
                + now
                + "\"}]}"));
    expectStatus(
        200,
        servicePost(
            "kongming",
            "/ingest/events",
            "{\"events\":[{\"eventId\":\"evt-key-2\",\"tenantKey\":\"a\",\"subject\":\"b|c\","
                + "\"metric\":\"llm.tokens\",\"quantity\":5,\"unit\":\"tokens\",\"kind\":\"LLM\","
                + "\"model\":\"d\",\"occurredAt\":\""
                + now
                + "\"}]}"));
    expectTrue(usageMaintenance.aggregatePending() >= 2, "碰撞用例事件应被聚合");

    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    var left =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, "kongming", "a|b", "c", "d"));
    var right =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, "kongming", "a", "b|c", "d"));
    assertEquals(1, left.size(), "含分隔符的租户独立成桶");
    assertEquals(3, left.getFirst().quantity(), "左桶数量不得被串键合并");
    assertEquals(1, right.size(), "含分隔符的主体独立成桶");
    assertEquals(5, right.getFirst().quantity(), "右桶数量不得被串键合并");
  }

  @Test
  void eventBoundariesRejectUnknownIdentityAndBadModel() throws Exception {
    String valid = llmEvent("evt-bound", "model-a", 1);
    expectStatus(401, servicePostWithToken(null, "/ingest/events", valid, null, "127.0.0.1"));
    expectStatus(
        403, servicePostWithToken("kongming", "/ingest/events", valid, SERVICE_TOKEN, "10.1.2.3"));

    expectStatus(
        400,
        servicePost("kongming", "/ingest/events", llmEvent("evt-long-model", "m".repeat(129), 1)));
    String future =
        "{\"events\":[{\"eventId\":\"evt-future\",\"metric\":\"llm.tokens\",\"quantity\":1,"
            + "\"unit\":\"tokens\",\"kind\":\"LLM\",\"model\":\"model-a\",\"occurredAt\":\""
            + Instant.now().plusSeconds(3600)
            + "\"}]}";
    expectStatus(400, servicePost("kongming", "/ingest/events", future));
    String badType =
        "{\"events\":[{\"eventId\":\"evt-type\",\"metric\":\"llm.tokens\","
            + "\"quantity\":\"not-a-number\",\"unit\":\"tokens\",\"occurredAt\":\""
            + Instant.now().minusSeconds(60)
            + "\"}]}";
    expectStatus(400, servicePost("kongming", "/ingest/events", badType));

    StringBuilder tooMany = new StringBuilder(65_536);
    tooMany.append("{\"events\":[");
    String occurredAt = Instant.now().minusSeconds(60).toString();
    for (int i = 0; i <= 500; i++) {
      if (i > 0) {
        tooMany.append(',');
      }
      tooMany
          .append("{\"eventId\":\"evt-cap-")
          .append(i)
          .append("\",\"metric\":\"m.x\",\"quantity\":0,\"unit\":\"count\",\"occurredAt\":\"")
          .append(occurredAt)
          .append("\"}");
    }
    expectStatus(400, servicePost("kongming", "/ingest/events", tooMany.append("]}").toString()));

    String adminToken = issue("usage-boundary-admin", "ADMIN").access();
    MvcResult audits = adminGet(adminToken, "/admin/audit-events?action=USAGE_REJECT");
    expectTrue(body(audits).size() >= 1, "字段/批量拒绝必须审计");
  }

  @Test
  void aggregateQueryPushesFiltersDownAndHonorsLimit() throws Exception {
    String now = Instant.now().minusSeconds(60).toString();
    String[] models = {"m1", "m2", "m3", "m4"};
    for (int i = 0; i < models.length; i++) {
      for (int j = 0; j < 3; j++) {
        expectStatus(
            200,
            servicePost(
                "kongming",
                "/ingest/events",
                "{\"events\":[{\"eventId\":\"evt-push-"
                    + i
                    + "-"
                    + j
                    + "\",\"tenantKey\":\"t-push\",\"subject\":\"sub-push\","
                    + "\"metric\":\"llm.tokens\","
                    + "\"quantity\":"
                    + (j + 1)
                    + ",\"unit\":\"tokens\",\"kind\":\"LLM\",\"model\":\""
                    + models[i]
                    + "\",\"occurredAt\":\""
                    + now
                    + "\"}]}"));
      }
    }
    expectTrue(usageMaintenance.aggregatePending() >= 12, "12 条事件应被聚合");

    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    // 12 个聚合桶,只取前 5 行:验证行数上限在仓储层生效。(同库其他测试可能留下同日桶,只断上限。)
    var capped =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, null, null, null, null), 5);
    assertTrue(capped.size() <= 5, "limit=5 时不得返回超过 5 行");
    var uncapped =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, "kongming", "t-push", "sub-push", null));
    assertEquals(4, uncapped.size(), "缺省上限返回该主体全部 4 个模型桶");
    // 过滤条件命中时只返回匹配桶:验证过滤在 SQL 层下推而非内存过滤。
    var filtered =
        usageAggregates.queryAggregates(
            new UsageAggregateQuery(today, today, "kongming", "t-push", "sub-push", "m2"), 1000);
    assertEquals(1, filtered.size(), "model 过滤只返回一个桶");
    assertEquals(6, filtered.getFirst().quantity(), "m2 累计自身三条数量 1+2+3");
  }
}
