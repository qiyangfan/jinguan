package com.longzhong.jinguan.entitlement;

import com.longzhong.jinguan.common.DomainKeys;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

/** 配额维度校验:维度/单位/限值显式,维度唯一。 */
@Component
class QuotaValidation {

  private static final int MAX_QUOTAS = 100;
  private static final int MAX_UNIT_LENGTH = 32;

  List<EntitlementViews.QuotaView> normalizeQuotas(List<EntitlementViews.QuotaView> input) {
    if (CollectionUtils.isEmpty(input)) {
      return List.of();
    }
    if (input.size() > MAX_QUOTAS) {
      throw new IllegalArgumentException("配额维度过多(上限 100)");
    }
    Set<String> dimensions = new HashSet<>();
    List<EntitlementViews.QuotaView> normalized = new ArrayList<>();
    for (EntitlementViews.QuotaView quota : input) {
      normalized.add(validateQuota(quota, dimensions));
    }
    return List.copyOf(normalized);
  }

  private EntitlementViews.QuotaView validateQuota(
      EntitlementViews.QuotaView quota, Set<String> dimensions) {
    String dimension = requireDimension(quota);
    String unit = requireUnit(quota);
    requireLimit(quota);
    if (!dimensions.add(dimension)) {
      throw new IllegalArgumentException("配额 dimension 重复: " + dimension);
    }
    return new EntitlementViews.QuotaView(dimension, unit, quota.limit());
  }

  private static String requireDimension(EntitlementViews.QuotaView quota) {
    if (quota == null) {
      throw new IllegalArgumentException("配额 dimension 需匹配 [a-z][a-z0-9_.-]{1,63}");
    }
    return DomainKeys.requireLoose(quota.dimension(), "配额 dimension");
  }

  private static String requireUnit(EntitlementViews.QuotaView quota) {
    if (StringUtils.isBlank(quota.unit()) || quota.unit().length() > MAX_UNIT_LENGTH) {
      throw new IllegalArgumentException("配额 unit 必填且不超过 32 字符");
    }
    return quota.unit();
  }

  private static void requireLimit(EntitlementViews.QuotaView quota) {
    if (quota.limit() < 0) {
      throw new IllegalArgumentException("配额 limit 必须非负");
    }
  }
}
