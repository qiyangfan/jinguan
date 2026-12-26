package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/** 模块声明护栏:每个业务域必须显式声明 allowedDependencies,防止新增模块漏写声明。 */
class ModulithDeclaredDepsTest {

  private static final Set<String> BUSINESS_MODULES =
      Set.of(
          "alerts",
          "audit",
          "catalog",
          "command",
          "common",
          "controlversion",
          "entitlement",
          "ingest",
          "lease",
          "oidc",
          "payment",
          "policy",
          "pricing",
          "projection",
          "ratelimit",
          "registry",
          "saga",
          "security",
          "serviceidentity",
          "snapshot",
          "tenant",
          "topology",
          "user",
          "wallet");

  @Test
  void everyBusinessModuleDeclaresExplicitDependencies() {
    ApplicationModules modules = ApplicationModules.of(JinguanApplication.class);
    Set<String> detected =
        modules.stream()
            .map(ApplicationModule::getIdentifier)
            .map(Object::toString)
            .collect(java.util.stream.Collectors.toSet());
    assertFalse(detected.isEmpty(), "至少应识别出业务模块");
    var missing = BUSINESS_MODULES.stream().filter(name -> !detected.contains(name)).toList();
    assertTrue(missing.isEmpty(), "未声明 allowedDependencies 的模块: " + missing);
  }
}
