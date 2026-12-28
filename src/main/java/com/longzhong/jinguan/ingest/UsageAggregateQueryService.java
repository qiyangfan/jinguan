package com.longzhong.jinguan.ingest;

import java.time.LocalDate;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理端用量聚合查询。 */
@Service
public class UsageAggregateQueryService {

  public static final int DEFAULT_LIMIT = 1000;
  public static final int MAX_LIMIT = 5000;

  private final UsageDailyAggregateRepository dailyAggregates;

  public UsageAggregateQueryService(UsageDailyAggregateRepository dailyAggregates) {
    this.dailyAggregates = dailyAggregates;
  }

  /** 聚合视图。 */
  public record AggregateView(
      String source,
      String tenantKey,
      String subject,
      String model,
      String metric,
      LocalDate day,
      long quantity) {}

  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public List<AggregateView> queryAggregates(UsageAggregateQuery query) {
    return queryAggregates(query, DEFAULT_LIMIT);
  }

  /** 维度过滤在数据库层完成;空白维度视为不过滤,limit 超 5000 拒绝。 */
  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public List<AggregateView> queryAggregates(UsageAggregateQuery query, int limit) {
    if (limit <= 0 || limit > MAX_LIMIT) {
      throw new IllegalArgumentException("limit 必须在 1..%d 之间: %d".formatted(MAX_LIMIT, limit));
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

  private static String normalize(String value) {
    return StringUtils.isBlank(value) ? null : value;
  }
}
