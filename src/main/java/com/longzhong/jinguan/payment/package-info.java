/**
 * 支付抽象域:订单生命周期与支付渠道回调。可依赖 common/lease(扫描互斥)/security(鉴权); 支付完成经 PaymentPaidEvent 事件驱动
 * wallet,反向依赖不存在。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"common", "lease", "security"})
package com.longzhong.jinguan.payment;
