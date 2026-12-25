package com.longzhong.jinguan.entitlement;

import com.longzhong.jinguan.common.ChangeReason;
import com.longzhong.jinguan.common.DomainKeys;

/** 套餐字段基础校验。 */
final class EntitlementValidator {

  private static final int MAX_NAME_LENGTH = 128;

  private EntitlementValidator() {}

  static String requirePlanKey(String planKey) {
    return DomainKeys.requireStrict(planKey, "plan_key");
  }

  static String requireName(String name) {
    if (name == null || name.isBlank() || name.length() > MAX_NAME_LENGTH) {
      throw new IllegalArgumentException("套餐名称必填且不超过 128 字符");
    }
    return name.trim();
  }

  static void requireReason(String reason) {
    ChangeReason.require(reason);
  }
}
