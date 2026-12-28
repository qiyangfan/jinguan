package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 多来源用量接收:幂等 (source,eventId,metric);LLM 计费行走 ingest,事件仅观测。 */
@Service
public class UsageEventService {

  private final UsageEventRepository events;
  private final UsageEventValidation validation;
  private final AuditRecorder recorder;

  public UsageEventService(
      UsageEventRepository events, UsageEventValidation validation, AuditRecorder recorder) {
    this.events = events;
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

  @Transactional(rollbackFor = Exception.class)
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
}
