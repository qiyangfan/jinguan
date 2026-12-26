/**
 * 告警域:告警事件投递与保留清理。可依赖 audit(审计记录)/lease(租约互斥)/security(投递通道 鉴权)/common(领域异常与键工具);alerts 自身被
 * saga/serviceidentity 依赖。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "lease", "security", "common"})
package com.longzhong.jinguan.alerts;
