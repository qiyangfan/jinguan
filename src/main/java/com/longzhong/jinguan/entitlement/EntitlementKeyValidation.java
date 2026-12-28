package com.longzhong.jinguan.entitlement;

import com.longzhong.jinguan.common.EntitlementKeys;
import com.longzhong.jinguan.registry.ServiceRegistryService;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

/** 权益键校验:键必须来自服务注册能力目录。 */
@Component
class EntitlementKeyValidation {

  private static final int MAX_ENTITLEMENTS = 500;

  private final ServiceRegistryService registry;

  EntitlementKeyValidation(ServiceRegistryService registry) {
    this.registry = registry;
  }

  List<String> normalizeEntitlements(List<String> input) {
    if (CollectionUtils.isEmpty(input)) {
      return List.of();
    }
    if (input.size() > MAX_ENTITLEMENTS) {
      throw new IllegalArgumentException("权益键过多(上限 500)");
    }
    Set<String> catalog = registry.capabilityCatalog();
    Set<String> normalized = new LinkedHashSet<>();
    for (String key : input) {
      normalized.add(EntitlementKeys.validate(key, catalog));
    }
    return List.copyOf(normalized);
  }
}
