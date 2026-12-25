package com.longzhong.jinguan.audit;

import com.longzhong.jinguan.security.BreakGlassIssuedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 把 break-glass 签发镜像进控制面审计:签发事务提交后才落库,回滚不留镜像。 */
@Component
public class BreakGlassAuditMirror {

  private final AuditRecorder recorder;

  public BreakGlassAuditMirror(AuditRecorder recorder) {
    this.recorder = recorder;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onIssued(BreakGlassIssuedEvent event) {
    recorder.record(
        AuditActor.user(event.subject(), "ADMIN"),
        AuditActions.BREAK_GLASS_ISSUE,
        "break-glass",
        null,
        null,
        "运维破窗签发短时 ADMIN",
        java.util.Map.of(
            "sourceIp", event.sourceIp(),
            "issuedAt", event.issuedAt().toString(),
            "expiresAt", event.expiresAt().toString()),
        "SUCCESS");
  }
}
