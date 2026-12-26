/**
 * 计量域:用量事件接入、日聚合、结算入账、密钥吊销与健康事件。可依赖 audit/common/lease/
 * registry(注册视图)/security(服务鉴权)/serviceidentity(服务身份)/user(主体查询)/ wallet(经 WalletService
 * 入账,账本纪律唯一入口)。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "audit",
      "common",
      "lease",
      "registry",
      "security",
      "serviceidentity",
      "user",
      "wallet"
    })
package com.longzhong.jinguan.ingest;
