/**
 * 流程域:多步管理操作 saga(蓝图定义、推进、补偿)。可依赖 alerts(告警)/audit(审计)/ command(经 SagaCommandGateway
 * 端口)/common/entitlement(权益步骤)/lease(互斥)/ security(鉴权)/tenant(租户步骤)。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "alerts",
      "audit",
      "command",
      "common",
      "entitlement",
      "lease",
      "security",
      "tenant"
    })
package com.longzhong.jinguan.saga;
