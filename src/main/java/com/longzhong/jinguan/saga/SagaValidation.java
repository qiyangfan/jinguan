package com.longzhong.jinguan.saga;

import com.longzhong.jinguan.common.ChangeReason;
import com.longzhong.jinguan.common.DomainKeys;

/** 流程启动通用规则:显式确认、变更原因与幂等键归一;类型专属校验在各 blueprint。 */
final class SagaValidation {

  private SagaValidation() {}

  /** 校验后的启动参数。 */
  record StartParams(
      String type, String tenantKey, String name, String planKey, String idempotencyKey) {}

  static String validateCommon(String reason, boolean confirmed) {
    if (!confirmed) {
      throw new IllegalArgumentException("启动跨域流程必须显式确认");
    }
    return ChangeReason.require(reason);
  }

  static String normalizeIdempotencyKey(String idempotencyKey) {
    return DomainKeys.normalizeIdempotencyKey(idempotencyKey);
  }
}
