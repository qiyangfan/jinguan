package com.longzhong.jinguan.command;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 在独立事务中写入命令及对应审计,让幂等键冲突能在事务外安全重读。 */
@Service
class CommandSubmitWriter {

  private final ControlCommandRepository commands;
  private final AuditRecorder recorder;
  private final int defaultMaxAttempts;

  CommandSubmitWriter(
      ControlCommandRepository commands,
      AuditRecorder recorder,
      @Value("${jinguan.commands.max-attempts:3}") int defaultMaxAttempts) {
    this.commands = commands;
    this.recorder = recorder;
    this.defaultMaxAttempts = defaultMaxAttempts;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
  ControlCommandEntity create(
      String serviceId,
      String action,
      int actionSchemaVersion,
      String paramsJson,
      String reason,
      String actorSubject,
      String idempotencyKey) {
    ControlCommandEntity command =
        commands.saveAndFlush(
            ControlCommandEntity.pending(
                serviceId,
                action,
                actionSchemaVersion,
                paramsJson,
                reason,
                actorSubject,
                idempotencyKey,
                defaultMaxAttempts));
    recorder.record(
        actorOf(actorSubject),
        AuditActions.COMMAND_SUBMIT,
        "command",
        command.getId(),
        null,
        reason,
        Map.of(
            "serviceId", serviceId,
            "action", action,
            "actionSchemaVersion", actionSchemaVersion,
            "idempotencyKey", idempotencyKey),
        AuditResults.SUCCESS);
    return command;
  }

  private static AuditActor actorOf(String actorSubject) {
    return StringUtils.isBlank(actorSubject)
        ? AuditActor.system()
        : AuditActor.user(actorSubject, "ADMIN");
  }
}
