/** 价目域:计价口径与下发视图(PricingView 与 muniu 契约对齐)。可依赖 audit/common/ controlversion(版本时钟)/security(鉴权)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "controlversion", "security"})
package com.longzhong.jinguan.pricing;
