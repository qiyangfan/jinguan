package com.longzhong.jinguan.saga;

import com.longzhong.jinguan.command.CommandStatus;
import java.time.Instant;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** 流程状态判定、服务归属与补偿描述解析(纯函数,便于单测与复用)。 */
final class SagaRules {

  /** 跨仓服务标识:新步骤由蓝图显式声明归属,旧步骤按动作推导,取值必须与此一致。 */
  static final String SERVICE_KONGMING = "kongming";

  static final String SERVICE_MUNIU = "muniu";

  private SagaRules() {}

  static boolean isTerminal(String status) {
    return SagaStatus.SUCCEEDED.equals(status)
        || SagaStatus.COMPENSATED.equals(status)
        || SagaStatus.BLOCKED.equals(status);
  }

  static boolean isStepDone(String status) {
    return SagaStatus.SUCCEEDED.equals(status) || SagaStatus.COMPENSATED.equals(status);
  }

  static boolean isCommandFailed(String status) {
    return CommandStatus.isFailed(status);
  }

  static boolean timedOut(Instant startedAt, int timeoutSeconds) {
    return startedAt != null && startedAt.plusSeconds(timeoutSeconds).isBefore(Instant.now());
  }

  /** 步骤的生效服务归属:旧步骤(V35 前落库,service_id 为空)按动作推导,新步骤以持久化契约为准。 */
  static String serviceIdOf(SagaStepEntity step) {
    return step.getServiceId() == null ? legacyServiceIdOf(step.getAction()) : step.getServiceId();
  }

  /** 步骤的生效补偿描述;无法确定完整补偿契约时返回 null,由调用方把流程落到 blocked。旧步骤按动作与流程上下文推导,新步骤读取持久化的补偿契约。 */
  static CompensationSpec compensationOf(
      SagaStepEntity step, SagaContextCodec codec, Map<String, Object> context) {
    if (step.getServiceId() == null) {
      String action = legacyCompensationActionOf(step.getAction());
      return action == null
          ? null
          : new CompensationSpec(action, 1, legacyCompensationParams(codec, context));
    }
    if (step.getCompensationAction() == null
        || step.getCompensationSchemaVersion() == null
        || step.getCompensationParamsJson() == null) {
      return null;
    }
    return new CompensationSpec(
        step.getCompensationAction(),
        step.getCompensationSchemaVersion(),
        codec.parseNode(step.getCompensationParamsJson()));
  }

  private static String legacyServiceIdOf(String action) {
    return SagaStatus.ACTION_TENANT_PROVISION.equals(action)
            || SagaStatus.ACTION_TENANT_DEPROVISION.equals(action)
        ? SERVICE_KONGMING
        : SERVICE_MUNIU;
  }

  private static String legacyCompensationActionOf(String action) {
    if (SagaStatus.ACTION_TENANT_PROVISION.equals(action)) {
      return SagaStatus.ACTION_TENANT_DEPROVISION;
    }
    if (SagaStatus.ACTION_PLAN_APPLY.equals(action)) {
      return SagaStatus.ACTION_PLAN_REVERT;
    }
    return null;
  }

  private static JsonNode legacyCompensationParams(
      SagaContextCodec codec, Map<String, Object> context) {
    var node = codec.objectNode();
    node.put(SagaStatus.PARAM_TENANT_KEY, (String) context.get(SagaStatus.CONTEXT_TENANT_KEY));
    return node;
  }

  /** 补偿命令三要素:动作、schema 版本与参数载荷。 */
  record CompensationSpec(String action, int schemaVersion, JsonNode params) {}
}
