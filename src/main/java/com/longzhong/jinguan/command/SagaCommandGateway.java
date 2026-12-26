package com.longzhong.jinguan.command;

import tools.jackson.databind.JsonNode;

/**
 * 流程(saga)域对命令域的提交/查询端口:跨模块仅引用本接口与其签名内类型, 不直连 command 内部 Service。提交幂等语义与 {@link
 * CommandService#submit} 一致。
 */
public interface SagaCommandGateway {

  /**
   * 提交服务命令;同一幂等键重复提交返回既有命令(replayed=true)。
   *
   * @param actor 提交者标识,审计与命令记录用
   * @param idempotencyKey 幂等键,跨重试/重放稳定
   */
  @SuppressWarnings("PMD.UseObjectForClearerAPI") // 参数为独立必填维度,容器对象只增样板
  SubmitResult submit(
      String serviceId,
      String action,
      int actionSchemaVersion,
      JsonNode params,
      String reason,
      String actor,
      String idempotencyKey);

  /** 提交结果:命令视图 + 是否重放。 */
  record SubmitResult(CommandView command, boolean replayed) {}

  /** 命令视图:跨模块契约字段与 CommandService.CommandView 对齐。 */
  record CommandView(
      String id,
      String serviceId,
      String action,
      int actionSchemaVersion,
      JsonNode params,
      String reason,
      String actor,
      String status,
      int attempts,
      int maxAttempts,
      String claimedBy,
      JsonNode result,
      String error,
      java.time.Instant createdAt,
      java.time.Instant updatedAt,
      java.time.Instant finishedAt) {}

  /** 按 id 取命令视图;不存在抛 NotFound。 */
  CommandView get(String id);
}
