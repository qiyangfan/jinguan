package com.longzhong.jinguan.ingest;

import java.time.Instant;

/** 校验后的用量事件字段;tenant/subject/entitlement/model 可为 null,source 取认证主体。 */
record UsageEventDraft(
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
