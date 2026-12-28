package com.longzhong.jinguan.common;

import org.apache.commons.lang3.StringUtils;

/** 管理面写操作变更原因的统一校验口径：必填且不超过 512 字符。 */
public final class ChangeReason {

  /** 变更原因长度上限。 */
  public static final int MAX_LENGTH = 512;

  private ChangeReason() {}

  /** 要求变更原因非空且不超过 512 字符；原样返回，供调用方透传。 */
  public static String require(String reason) {
    if (StringUtils.isBlank(reason) || reason.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("变更原因必填且不超过 512 字符");
    }
    return reason;
  }
}
