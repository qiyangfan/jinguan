/** 用户域:用户账号、会话与封禁。可依赖 audit(审计)/common/lease(互斥)/security(鉴权)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "lease", "security"})
package com.longzhong.jinguan.user;
