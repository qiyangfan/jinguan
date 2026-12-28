package com.longzhong.jinguan.common;

import java.util.UUID;
import org.apache.commons.lang3.StringUtils;

/** 账本 refId 前缀的统一登记点：一切资金幂等键的前缀收敛于此，防止跨模块漂移。 */
public final class LedgerRefs {

  /** 计量结算扣账前缀。 */
  public static final String USAGE = "usage:";

  /** 支付入账前缀。 */
  public static final String PAYMENT = "pay:";

  /** 管理员手工入账前缀。 */
  public static final String MANUAL_TOPUP = "manual-";

  /** 管理员调账扣减前缀。 */
  public static final String MANUAL_ADJUST = "adjust-";

  private LedgerRefs() {}

  /** 计量结算的账本幂等键。 */
  public static String forUsage(String usageId) {
    return USAGE + usageId;
  }

  /** 支付入账的账本幂等键。 */
  public static String forPayment(String orderId) {
    return PAYMENT + orderId;
  }

  /** 管理员手工入账的账本幂等键；未提供时生成随机键。 */
  public static String forManualTopup(String refId) {
    return StringUtils.isBlank(refId) ? MANUAL_TOPUP + UUID.randomUUID() : refId;
  }

  /** 管理员调账扣减的账本幂等键；未提供时生成随机键。 */
  public static String forManualAdjust(String refId) {
    return StringUtils.isBlank(refId) ? MANUAL_ADJUST + UUID.randomUUID() : refId;
  }
}
