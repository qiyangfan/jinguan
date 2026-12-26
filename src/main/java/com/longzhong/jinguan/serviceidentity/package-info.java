/** 服务身份域:服务身份、scope 鉴权与服务认证拒绝处理。可依赖 alerts(拒绝告警)/audit(审计)/common。 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"alerts", "audit", "common"})
package com.longzhong.jinguan.serviceidentity;
