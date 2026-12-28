package com.longzhong.jinguan.saga;

import com.longzhong.jinguan.common.DomainKeys;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/** 租户开通流程:创建租户 → 绑定套餐 → 服务开通 → 套餐下发。 */
@Component
class TenantOnboardBlueprint implements SagaBlueprint {

  private static final int MAX_NAME = 128;

  @Override
  public String type() {
    return SagaStatus.TENANT_ONBOARD;
  }

  @Override
  public SagaValidation.StartParams validate(Map<String, Object> params) {
    String tenantKey = requireKey(stringParam(params, SagaStatus.CONTEXT_TENANT_KEY), "tenantKey");
    String name = requireName(stringParam(params, SagaStatus.CONTEXT_NAME));
    String planKey = requireKey(stringParam(params, SagaStatus.CONTEXT_PLAN_KEY), "planKey");
    return new SagaValidation.StartParams(
        SagaStatus.TENANT_ONBOARD, tenantKey, name, planKey, null);
  }

  @Override
  public List<SagaStepEntity> steps(
      SagaValidation.StartParams validated, String sagaId, SagaContextCodec codec) {
    return List.of(
        SagaStepEntity.define(
            sagaId, 1, SagaStatus.STEP_CREATE_TENANT, SagaStatus.STEP_ADMIN, null, null, "{}"),
        SagaStepEntity.define(
            sagaId, 2, SagaStatus.STEP_BIND_PLAN, SagaStatus.STEP_ADMIN, null, null, "{}"),
        SagaStepEntity.defineService(
            sagaId,
            3,
            SagaStatus.STEP_TENANT_PROVISION,
            SagaRules.SERVICE_KONGMING,
            SagaStatus.ACTION_TENANT_PROVISION,
            1,
            codec.serialize(Map.of(SagaStatus.PARAM_TENANT_KEY, validated.tenantKey())),
            SagaStatus.ACTION_TENANT_DEPROVISION,
            1,
            codec.serialize(Map.of(SagaStatus.PARAM_TENANT_KEY, validated.tenantKey()))),
        SagaStepEntity.defineService(
            sagaId,
            4,
            SagaStatus.STEP_PLAN_APPLY,
            SagaRules.SERVICE_MUNIU,
            SagaStatus.ACTION_PLAN_APPLY,
            1,
            codec.serialize(
                Map.of(
                    SagaStatus.PARAM_TENANT_KEY, validated.tenantKey(),
                    SagaStatus.PARAM_PLAN_KEY, validated.planKey())),
            SagaStatus.ACTION_PLAN_REVERT,
            1,
            codec.serialize(Map.of(SagaStatus.PARAM_TENANT_KEY, validated.tenantKey()))));
  }

  private static String stringParam(Map<String, Object> params, String key) {
    if (params == null) {
      return null;
    }
    Object value = params.get(key);
    return value instanceof String text && StringUtils.isNotBlank(text) ? text.trim() : null;
  }

  private static String requireKey(String value, String field) {
    return DomainKeys.requireStrict(value, field);
  }

  private static String requireName(String name) {
    if (StringUtils.isBlank(name) || name.length() > MAX_NAME) {
      throw new IllegalArgumentException("name 必填且不超过 " + MAX_NAME + " 字符");
    }
    return name;
  }
}
