package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.longzhong.jinguan.ingest.UsageEventService;
import com.longzhong.jinguan.ingest.UsageMaintenanceService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/** 用量原始事件清理按主键分批,每批独立事务,不遗漏过期事件也不删除未聚合事件。 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-usage-purge;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.service-auth.local-token=test-service-token",
      "jinguan.usage.purge-batch-size=2"
    })
class UsageEventPurgeBatchIntegrationTest extends ControlTestSupport {

  @Autowired UsageEventService usageEvents;
  @Autowired UsageMaintenanceService usageMaintenance;
  @Autowired JdbcTemplate jdbc;

  @Test
  void purgeDeletesExpiredAggregatedEventsAcrossBatches() {
    Instant occurredAt = Instant.now().minus(2, ChronoUnit.HOURS);
    List<UsageEventService.EventInput> inputs = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      inputs.add(
          new UsageEventService.EventInput(
              "evt-purge-" + i,
              "tenant-purge",
              "subject-purge",
              null,
              "model-purge",
              "llm.tokens",
              1,
              "tokens",
              "LLM",
              occurredAt));
    }
    usageEvents.accept("kongming", inputs);
    assertEquals(5, usageMaintenance.aggregatePending(), "预置事件应全部聚合");
    usageEvents.accept(
        "kongming",
        List.of(
            new UsageEventService.EventInput(
                "evt-purge-keep",
                "tenant-purge",
                "subject-purge",
                null,
                "model-purge",
                "llm.tokens",
                1,
                "tokens",
                "LLM",
                occurredAt)));

    int purged = usageMaintenance.purgeAggregated(Instant.now().plus(1, ChronoUnit.DAYS));

    assertEquals(5, purged, "5 条已聚合事件须跨 2 条一批全部删除");
    Integer aggregatedLeft =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM usage_events WHERE event_id LIKE 'evt-purge-%'"
                + " AND event_id <> 'evt-purge-keep'",
            Integer.class);
    assertEquals(0, aggregatedLeft, "分批清理后不得残留已聚合事件");
    Integer unaggregatedLeft =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM usage_events WHERE event_id = 'evt-purge-keep'", Integer.class);
    assertEquals(1, unaggregatedLeft, "未聚合事件不得被清理");
  }
}
