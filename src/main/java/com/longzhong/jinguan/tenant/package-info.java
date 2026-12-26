/** 租户域:租户生命周期与状态管理。可依赖 audit/common/controlversion/security(鉴权)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "controlversion", "security"})
package com.longzhong.jinguan.tenant;
