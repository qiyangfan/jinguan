package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import com.longzhong.jinguan.common.ForbiddenException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 多来源用量接收与聚合:幂等 (source,eventId,metric);LLM 计费行走 ingest,事件仅观测。 */
@Service
public class UsageEventService {

  private final UsageEventRepository events;
  private final UsageDailyAggregateRepository dailyAggregates;
  private final UsageEventValidation validation;
  private final AuditRecorder recorder;

  public UsageEventService(
      UsageEventRepository events,
      UsageDailyAggregateRepository dailyAggregates,
      UsageEventValidation validation,
      AuditRecorder recorder) {
    this.events = events;
    this.dailyAggregates = dailyAggregates;
    this.validation = validation;
    this.recorder = recorder;
  }

  /** 单条事件输入。 */
  public record EventInput(
      String eventId,
      String tenantKey,
      String subject,
      String entitlementKey,
      String model,
      String metric,
      long quantity,
      String unit,
      String kind,
      Instant occurredAt) {}

  /** 批量结果。 */
  public record BatchResult(int received, int accepted, int replayed) {}

  /** 聚合视图。 */
  public record AggregateView(
      String source,
      String tenantKey,
      String subject,
      String model,
      String metric,
      LocalDate day,
      long quantity) {}

  @Transactional
  public BatchResult accept(String source, List<EventInput> inputs) {
    int received = 0;
    int accepted = 0;
    int replayed = 0;
    for (EventInput input : inputs) {
      received++;
      UsageEventDraft normalized = validation.normalize(input);
      if (events.existsBySourceAndEventIdAndMetric(
          source, normalized.eventId(), normalized.metric())) {
        replayed++;
        continue;
      }
      events.save(UsageEventEntity.of(source, normalized));
      accepted++;
    }
    recorder.record(
        AuditActor.service(source),
        AuditActions.USAGE_RECEIVE,
        "usage-batch",
        null,
        null,
        null,
        Map.of("received", received, "accepted", accepted, "replayed", replayed),
        AuditResults.SUCCESS);
    return new BatchResult(received, accepted, replayed);
  }

  /** 聚合未聚合事件到日聚合,并标记已聚合;可重复执行(幂等靠 aggregated_at 标记)。 */
  @SuppressWarnings("PMD.AvoidInstantiatingObjectsInLoops") // 每个聚合键仅创建一个累积器,与行数无关
  @Transactional
  public int aggregatePending() {
    List<UsageEventEntity> pending =
        events.findByAggregatedAtIsNullOrderByOccurredAtAsc(Limit.of(2000));
    if (pending.isEmpty()) {
      return 0;
    }
    Map<GroupKey, Group> groups = new LinkedHashMap<>();
    for (UsageEventEntity event : pending) {
      LocalDate day = event.getOccurredAt().atZone(ZoneOffset.UTC).toLocalDate();
      GroupKey key =
          new GroupKey(
              event.getSource(),
              nullToEmpty(event.getTenantKey()),
              nullToEmpty(event.getSubject()),
              nullToEmpty(event.getModel()),
              event.getMetric(),
              day);
      Group group = groups.get(key);
      if (group == null) {
        group = new Group(event, day);
        groups.put(key, group);
      }
      group.add(event.getQuantity());
    }
    for (Group group : groups.values()) {
      persistGroup(group);
    }
    pending.forEach(UsageEventEntity::markAggregated);
    events.saveAll(pending);
    recorder.record(
        AuditActor.system(),
        AuditActions.USAGE_AGGREGATE,
        "usage-event",
        null,
        null,
        null,
        Map.of("aggregatedEvents", pending.size(), "groups", groups.size()),
        AuditResults.SUCCESS);
    return pending.size();
  }

  private void persistGroup(Group group) {
    UsageEventEntity sample = group.sample;
    var existing =
        dailyAggregates.findBySourceAndTenantKeyAndSubjectAndModelAndMetricAndDay(
            sample.getSource(),
            nullToEmpty(sample.getTenantKey()),
            nullToEmpty(sample.getSubject()),
            nullToEmpty(sample.getModel()),
            sample.getMetric(),
            group.day);
    if (existing.isPresent()) {
      existing.get().addQuantity(group.quantity);
      dailyAggregates.save(existing.get());
    } else {
      dailyAggregates.save(
          UsageDailyAggregateEntity.of(
              sample.getSource(),
              nullToEmpty(sample.getTenantKey()),
              nullToEmpty(sample.getSubject()),
              nullToEmpty(sample.getModel()),
              sample.getMetric(),
              group.day,
              group.quantity));
    }
  }

  /** 只清理已聚合事件;未聚合事件保留。按主键分批删除,避免一次性载入全部过期实体。 */
  @Transactional
  public int purgeAggregated(Instant cutoff) {
    int purged = events.deleteAggregatedBefore(cutoff);
    if (purged == 0) {
      return 0;
    }
    recorder.record(
        AuditActor.system(),
        AuditActions.USAGE_PURGE,
        "usage-event",
        null,
        null,
        "已聚合原始事件保留期清理",
        Map.of("purged", purged, "cutoff", cutoff.toString()),
        AuditResults.SUCCESS);
    return purged;
  }

  /** 聚合查询行数上限:接口缺省 1000 行,请求显式超过 5000 行时拒绝,防止全表拉取。 */
  public static final int AGGREGATE_DEFAULT_LIMIT = 1000;

  public static final int AGGREGATE_MAX_LIMIT = 5000;

  @Transactional(readOnly = true)
  public List<AggregateView> queryAggregates(UsageAggregateQuery query) {
    return queryAggregates(query, AGGREGATE_DEFAULT_LIMIT);
  }

  /** 维度过载查询:过滤与行数上限在数据库层完成;空白维度视为不过滤,limit 超 5000 拒绝。 */
  @Transactional(readOnly = true)
  public List<AggregateView> queryAggregates(UsageAggregateQuery query, int limit) {
    if (limit <= 0 || limit > AGGREGATE_MAX_LIMIT) {
      throw new IllegalArgumentException(
          "limit 必须在 1..%d 之间: %d".formatted(AGGREGATE_MAX_LIMIT, limit));
    }
    return dailyAggregates
        .queryFiltered(
            query.from(),
            query.to(),
            normalize(query.source()),
            normalize(query.tenant()),
            normalize(query.subject()),
            normalize(query.model()),
            Limit.of(limit))
        .stream()
        .map(a ->
            new AggregateView(
                a.getSource(),
                a.getTenantKey(),
                a.getSubject(),
                a.getModel(),
                a.getMetric(),
                a.getDay(),
                a.getQuantity()))
        .toList();
  }

  /** 查询维度归一化:空白串按不过滤处理,避免 SQL 空串与 NULL 语义差异外泄到仓储层。 */
  private static String normalize(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  /** 健康通道的服务绑定校验:健康事件只能来自所属服务。 */
  public static void requireOwnService(String principalServiceId, String bodyServiceId) {
    if (bodyServiceId == null || !bodyServiceId.equals(principalServiceId)) {
      throw new ForbiddenException("服务身份与健康事件来源不一致");
    }
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  /** 聚合键用结构化记录,避免维度值含分隔符时串键;tenant/subject/model 已归一为空串。 */
  private record GroupKey(
      String source,
      String tenantKey,
      String subject,
      String model,
      String metric,
      LocalDate day) {}

  private static final class Group {
    private final UsageEventEntity sample;
    private final LocalDate day;
    private long quantity;

    private Group(UsageEventEntity sample, LocalDate day) {
      this.sample = sample;
      this.day = day;
    }

    private void add(long delta) {
      this.quantity += delta;
    }
  }
}
