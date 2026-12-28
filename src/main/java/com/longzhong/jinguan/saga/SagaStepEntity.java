package com.longzhong.jinguan.saga;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** 流程步骤:管理步骤直接执行,服务步骤经声明式命令;补偿同样幂等。 */
@Entity
@Table(name = "saga_steps")
public class SagaStepEntity {

  @Id
  @Column(nullable = false, length = 36)
  private String id;

  @Column(name = "saga_id", nullable = false, length = 36)
  private String sagaId;

  @Column(nullable = false)
  private int seq;

  @Column(nullable = false, length = 64)
  private String name;

  @Column(nullable = false, length = 16)
  private String kind;

  @Column(length = 64)
  private String action;

  @Column(name = "action_schema_version")
  private Integer actionSchemaVersion;

  @Column(name = "params_json", columnDefinition = "TEXT")
  private String paramsJson;

  @Column(name = "service_id", length = 64)
  private String serviceId;

  @Column(name = "compensation_action", length = 64)
  private String compensationAction;

  @Column(name = "compensation_schema_version")
  private Integer compensationSchemaVersion;

  @Column(name = "compensation_params_json", columnDefinition = "TEXT")
  private String compensationParamsJson;

  @Column(name = "command_id", length = 36)
  private String commandId;

  @Column(nullable = false, length = 16)
  private String status;

  @Column(nullable = false)
  private int attempts;

  @Column(length = 1024)
  private String error;

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "finished_at")
  private Instant finishedAt;

  /** JPA 无参构造。 */
  protected SagaStepEntity() {}

  static SagaStepEntity define(
      String sagaId,
      int seq,
      String name,
      String kind,
      String action,
      Integer actionSchemaVersion,
      String paramsJson) {
    SagaStepEntity entity = new SagaStepEntity();
    entity.id = UUID.randomUUID().toString();
    entity.sagaId = sagaId;
    entity.seq = seq;
    entity.name = name;
    entity.kind = kind;
    entity.action = action;
    entity.actionSchemaVersion = actionSchemaVersion;
    entity.paramsJson = paramsJson;
    entity.status = "PENDING";
    entity.attempts = 0;
    return entity;
  }

  static SagaStepEntity defineService(
      String sagaId,
      int seq,
      String name,
      String serviceId,
      String action,
      int actionSchemaVersion,
      String paramsJson,
      String compensationAction,
      int compensationSchemaVersion,
      String compensationParamsJson) {
    SagaStepEntity entity =
        define(sagaId, seq, name, SagaStatus.STEP_SERVICE, action, actionSchemaVersion, paramsJson);
    entity.serviceId = serviceId;
    entity.compensationAction = compensationAction;
    entity.compensationSchemaVersion = compensationSchemaVersion;
    entity.compensationParamsJson = compensationParamsJson;
    return entity;
  }

  void markRunning() {
    this.status = "RUNNING";
    this.attempts++;
    this.startedAt = Instant.now();
  }

  void attachCommand(String nextCommandId) {
    this.commandId = nextCommandId;
  }

  void markSucceeded() {
    this.status = "SUCCEEDED";
    this.finishedAt = Instant.now();
  }

  void markFailed(String failure) {
    this.status = "FAILED";
    this.error = truncate(failure);
    this.finishedAt = Instant.now();
  }

  void markCompensated() {
    this.status = "COMPENSATED";
    this.finishedAt = Instant.now();
  }

  void markBlocked(String failure) {
    this.status = "BLOCKED";
    this.error = truncate(failure);
    this.finishedAt = Instant.now();
  }

  private static String truncate(String value) {
    // null 时落「失败」占位,截断上限 1000 统一走 DomainKeys。
    return value == null ? "失败" : com.longzhong.jinguan.common.DomainKeys.truncate(value, 1000);
  }

  public String getId() {
    return id;
  }

  public String getSagaId() {
    return sagaId;
  }

  public int getSeq() {
    return seq;
  }

  public String getName() {
    return name;
  }

  public String getKind() {
    return kind;
  }

  public String getAction() {
    return action;
  }

  public Integer getActionSchemaVersion() {
    return actionSchemaVersion;
  }

  public String getParamsJson() {
    return paramsJson;
  }

  public String getServiceId() {
    return serviceId;
  }

  public String getCompensationAction() {
    return compensationAction;
  }

  public Integer getCompensationSchemaVersion() {
    return compensationSchemaVersion;
  }

  public String getCompensationParamsJson() {
    return compensationParamsJson;
  }

  public String getCommandId() {
    return commandId;
  }

  public String getStatus() {
    return status;
  }

  public int getAttempts() {
    return attempts;
  }

  public String getError() {
    return error;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getFinishedAt() {
    return finishedAt;
  }
}
