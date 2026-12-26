package com.longzhong.jinguan.payment;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/** 订单查询应答:本地状态、渠道侧状态与金额。金额以字符串承载保证前端精度。 */
public record OrderQueryView(
    @JsonSerialize(using = ToStringSerializer.class) String orderId,
    String providerStatus,
    String status,
    @JsonSerialize(using = ToStringSerializer.class) long amountCredits) {}
