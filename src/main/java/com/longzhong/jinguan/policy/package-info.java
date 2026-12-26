/** 策略包域:策略包与下发管理。可依赖 audit/common/controlversion/security/serviceidentity/ tenant(租户校验)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "audit",
      "common",
      "controlversion",
      "security",
      "serviceidentity",
      "tenant"
    })
package com.longzhong.jinguan.policy;
