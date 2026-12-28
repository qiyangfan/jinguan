package com.longzhong.jinguan.common;

import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;

/** 领域键的统一形态：严格键（tenant/plan/package）与宽松键（entry/metric/dimension）。 */
public final class DomainKeys {

  /** 严格键：小写字母或数字开头，2~63 位，仅含小写字母、数字、下划线、连字符。 */
  public static final Pattern STRICT = Pattern.compile("[a-z0-9][a-z0-9_-]{1,62}");

  /** 宽松键：允许点号分层，2~64 位。 */
  public static final Pattern LOOSE = Pattern.compile("[a-z][a-z0-9_.-]{1,63}");

  /** 幂等键长度上限。 */
  public static final int MAX_IDEMPOTENCY_KEY = 128;

  private DomainKeys() {}

  /** 要求匹配严格键形态；不匹配抛 IllegalArgumentException。 */
  public static String requireStrict(String key, String fieldLabel) {
    if (key == null || !STRICT.matcher(key).matches()) {
      throw new IllegalArgumentException(fieldLabel + " 需匹配 [a-z0-9][a-z0-9_-]{1,62}");
    }
    return key;
  }

  /** 要求匹配宽松键形态；不匹配抛 IllegalArgumentException。 */
  public static String requireLoose(String key, String fieldLabel) {
    if (key == null || !LOOSE.matcher(key).matches()) {
      throw new IllegalArgumentException(fieldLabel + " 需匹配 [a-z][a-z0-9_.-]{1,63}");
    }
    return key;
  }

  /** 归一幂等键：空白视为未提供返回 null，其余去首尾空白；超 128 字符拒绝。 */
  public static String normalizeIdempotencyKey(String idempotencyKey) {
    String key = StringUtils.isBlank(idempotencyKey) ? null : idempotencyKey.trim();
    if (key != null && key.length() > MAX_IDEMPOTENCY_KEY) {
      throw new IllegalArgumentException("idempotencyKey 不超过 128 字符");
    }
    return key;
  }

  /** 截断到 max 字符，null 原样返回；用于有限长字段落库前保护。 */
  public static String truncate(String value, int max) {
    if (value == null) {
      return null;
    }
    return value.length() <= max ? value : value.substring(0, max);
  }
}
