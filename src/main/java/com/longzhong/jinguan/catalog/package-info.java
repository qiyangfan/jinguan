/**
 * 价目目录域:价目条目维护与市场目录管理。可依赖 audit(变更审计)/common/controlversion
 * (控制版本)/projection(投影读侧)/registry(服务存在性校验)/security(鉴权)/tenant(租户校验)。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "audit",
      "common",
      "controlversion",
      "projection",
      "registry",
      "security",
      "tenant"
    })
package com.longzhong.jinguan.catalog;
