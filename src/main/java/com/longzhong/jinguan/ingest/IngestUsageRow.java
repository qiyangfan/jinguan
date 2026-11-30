package com.longzhong.jinguan.ingest;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** muniu UsageRow 的接收形态；Go 按字段名输出 PascalCase，属性名必须逐字段一致。 */
public record IngestUsageRow(
    String ID,
    String RequestID,
    String TenantID,
    String APIKeyID,
    String Provider,
    String ModelAlias,
    String UpstreamModel,
    boolean Stream,
    String Status,
    String ErrorClass,
    long PromptTokens,
    long CompletionTokens,
    long ReasoningTokens,
    long CachedTokens,
    long VisionTokens,
    boolean Estimated,
    long CostCredits,
    String Currency,
    Long LatencyFirstTokenMs,
    long LatencyTotalMs,
    String CreatedAt) {

  /** 契约字段白名单：与 record 组件同名，未知字段直接拒绝。 */
  public static final Set<String> FIELDS =
      Arrays.stream(IngestUsageRow.class.getRecordComponents())
          .map(RecordComponent::getName)
          .collect(Collectors.toUnmodifiableSet());

  public boolean isSuccess() {
    return "ok".equals(Status);
  }
}
