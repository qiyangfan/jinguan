/** 投影域:控制面变更投影与只读快照装配。可依赖 audit(审计)/common/lease(互斥)/security(鉴权)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "lease", "security"})
package com.longzhong.jinguan.projection;
