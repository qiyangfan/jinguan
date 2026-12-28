package com.longzhong.jinguan.tenant;

import com.longzhong.jinguan.common.ChangeReason;
import com.longzhong.jinguan.common.DomainKeys;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;

/** 租户域输入校验;失败抛 IllegalArgumentException(400)。 */
final class TenantValidation {

  static final Pattern SUBJECT =
      Pattern.compile(
          "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
  private static final Set<String> ROLES = Set.of("OWNER", "ADMIN", "MEMBER");
  private static final int MAX_NAME = 128;

  private TenantValidation() {}

  static void requireReason(String reason) {
    ChangeReason.require(reason);
  }

  static String requireTenantKey(String tenantKey) {
    return DomainKeys.requireStrict(tenantKey, "tenant_key");
  }

  static void validateSubject(String subject) {
    if (subject == null || !SUBJECT.matcher(subject).matches()) {
      throw new IllegalArgumentException("subject 必须是 Keycloak UUID");
    }
  }

  static String requireName(String name) {
    if (StringUtils.isBlank(name) || name.length() > MAX_NAME) {
      throw new IllegalArgumentException("租户名称必填且不超过 128 字符");
    }
    return name.trim();
  }

  static String requireRole(String role) {
    String normalized = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
    if (!ROLES.contains(normalized)) {
      throw new IllegalArgumentException("粗角色只能是 OWNER/ADMIN/MEMBER");
    }
    return normalized;
  }
}
