package com.longzhong.jinguan.payment;

import java.time.Instant;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/** 支付订单的对外视图:字段与 MockOrderEntity 序列化形态逐一对齐(orderId/金额序列化为字符串), 控制器不直出 JPA 实体,内部字段演进不外泄。 */
public record MockOrderView(
    @JsonSerialize(using = ToStringSerializer.class) String orderId,
    String subject,
    @JsonSerialize(using = ToStringSerializer.class) long amountCredits,
    String currency,
    String status,
    Instant createdAt,
    Instant paidAt,
    Instant expiresAt) {

  /** 从订单实体装配视图;字段集即对外契约,新增实体字段须显式评估是否外泄。 */
  public static MockOrderView of(MockOrderEntity order) {
    return new MockOrderView(
        order.getOrderId(),
        order.getSubject(),
        order.getAmountCredits(),
        order.getCurrency(),
        order.getStatus(),
        order.getCreatedAt(),
        order.getPaidAt(),
        order.getExpiresAt());
  }
}
