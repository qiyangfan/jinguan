package com.longzhong.jinguan.alerts;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 告警投递记录保留清理:只清理终态记录,清理留审计。 */
@Service
@SuppressWarnings("PMD.DoNotUseThreads") // 调度任务以线程中断作为协作停止信号
public class AlertRetentionService {

  private final AlertEventRepository repository;
  private final AuditRecorder recorder;

  public AlertRetentionService(AlertEventRepository repository, AuditRecorder recorder) {
    this.repository = repository;
    this.recorder = recorder;
  }

  @Transactional(rollbackFor = Exception.class)
  public int purgeTerminal(Instant cutoff) {
    if (Thread.currentThread().isInterrupted()) {
      return 0;
    }
    List<AlertEventEntity> expired =
        repository.findByStatusInAndCreatedAtBefore(AlertStatus.TERMINAL, cutoff);
    if (expired.isEmpty() || Thread.currentThread().isInterrupted()) {
      return 0;
    }
    repository.deleteAll(expired);
    recorder.record(
        AuditActor.system(),
        AuditActions.ALERT_PURGE,
        "alert",
        null,
        null,
        "告警记录保留期清理",
        Map.of("purged", expired.size(), "cutoff", cutoff.toString()),
        AuditResults.SUCCESS);
    return expired.size();
  }
}
