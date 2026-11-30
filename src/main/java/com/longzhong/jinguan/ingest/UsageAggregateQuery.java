package com.longzhong.jinguan.ingest;

import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.format.annotation.DateTimeFormat;

/** 用量聚合查询条件;默认近 30 天(UTC),from 不得晚于 to,空白维度视为不过滤。 */
public record UsageAggregateQuery(
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
    String source,
    String tenant,
    String subject,
    String model) {

  public UsageAggregateQuery {
    LocalDate end = to == null ? LocalDate.now(ZoneOffset.UTC) : to;
    LocalDate start = from == null ? end.minusDays(30) : from;
    if (start.isAfter(end)) {
      throw new IllegalArgumentException("from 不能晚于 to");
    }
    from = start;
    to = end;
  }
}
