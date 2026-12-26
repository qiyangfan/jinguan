package com.longzhong.jinguan.payment;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/** 下单应答:订单号、渠道、金额与收银台地址。金额以字符串承载保证前端精度。 */
public record CreatedOrderView(
    @JsonSerialize(using = ToStringSerializer.class) String orderId,
    String provider,
    @JsonSerialize(using = ToStringSerializer.class) long amountCredits,
    String payUrl) {}
