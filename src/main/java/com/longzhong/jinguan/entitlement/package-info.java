/** 权益域:套餐、租户套餐绑定与权益查询。可依赖 audit/common/controlversion/registry (服务校验)/security/tenant(租户校验)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "controlversion", "registry", "security", "tenant"})
package com.longzhong.jinguan.entitlement;
