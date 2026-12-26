package com.longzhong.jinguan.payment;

/** 回调处理应答:订单号、终态状态与是否为重复回调的幂等重放。 */
public record CallbackResultView(String orderId, String status, boolean replayed) {}
