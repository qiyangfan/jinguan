/**
 * 钱包域:钱包账本(append-only 纪律唯一入口 WalletService)与充值。可依赖 audit(审计)/ common/payment(PaymentPaidEvent
 * 事件)/security(鉴权)/user(封禁校验)。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "payment", "security", "user"})
package com.longzhong.jinguan.wallet;
