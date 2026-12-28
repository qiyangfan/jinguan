package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.common.DomainKeys;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/** 多来源用量事件校验:维度长度、模型可选、时间不超前;LLM 事件仅作非计费观测。 */
@Component
class UsageEventValidation {

  private static final Set<String> KINDS = Set.of("PRODUCT", "LLM");

  UsageEventDraft normalize(UsageEventService.EventInput input) {
    if (input == null) {
      throw new IllegalArgumentException("事件不能为空");
    }
    final String eventId = requireText(input.eventId(), "eventId", 128);
    String metric = requireText(input.metric(), "metric", 64);
    DomainKeys.requireLoose(metric, "metric");
    String unit = requireText(input.unit(), "unit", 32);
    String kind = normalizeKind(input.kind());
    if (input.quantity() < 0) {
      throw new IllegalArgumentException("quantity 必须非负");
    }
    requireOccurredAt(input.occurredAt());
    return new UsageEventDraft(
        eventId,
        optionalText(input.tenantKey(), 64, "tenantKey"),
        optionalText(input.subject(), 64, "subject"),
        optionalText(input.entitlementKey(), 128, "entitlementKey"),
        optionalText(input.model(), 128, "model"),
        metric,
        input.quantity(),
        unit,
        kind,
        input.occurredAt());
  }

  private static String normalizeKind(String kind) {
    String normalized =
        StringUtils.isBlank(kind) ? "PRODUCT" : kind.trim().toUpperCase(Locale.ROOT);
    if (!KINDS.contains(normalized)) {
      throw new IllegalArgumentException("kind 只能是 PRODUCT/LLM");
    }
    return normalized;
  }

  private static void requireOccurredAt(Instant occurredAt) {
    if (occurredAt == null) {
      throw new IllegalArgumentException("occurredAt 必填");
    }
    if (occurredAt.isAfter(Instant.now().plusSeconds(600))) {
      throw new IllegalArgumentException("occurredAt 超前于当前时间过多");
    }
  }

  private static String requireText(String value, String field, int max) {
    if (StringUtils.isBlank(value) || value.length() > max) {
      throw new IllegalArgumentException(field + " 必填且不超过 " + max + " 字符");
    }
    return value.trim();
  }

  private static String optionalText(String value, int max, String field) {
    if (StringUtils.isBlank(value)) {
      return null;
    }
    if (value.length() > max) {
      throw new IllegalArgumentException(field + " 不超过 " + max + " 字符");
    }
    return value.trim();
  }
}
