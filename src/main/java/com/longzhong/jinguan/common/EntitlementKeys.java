package com.longzhong.jinguan.common;

import java.util.Set;
import org.apache.commons.lang3.StringUtils;

/** 权益键的统一校验口径：非空、不超过 128 字符、必须在服务注册能力目录中声明。 */
public final class EntitlementKeys {

  /** 权益键长度上限。 */
  public static final int MAX_LENGTH = 128;

  private EntitlementKeys() {}

  /** 校验单个权益键；不合法抛 IllegalArgumentException，合法原样返回。 */
  public static String validate(String key, Set<String> capabilityCatalog) {
    if (StringUtils.isBlank(key) || key.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("权益键必须非空且不超过 128 字符");
    }
    if (!capabilityCatalog.contains(key)) {
      throw new IllegalArgumentException("权益键未在服务注册能力目录中声明: " + key);
    }
    return key;
  }
}
