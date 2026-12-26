/** 限流域:认证与控制面限流原语。可依赖 audit(拒绝审计)/common/security(限流目标判定)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "security"})
package com.longzhong.jinguan.ratelimit;
