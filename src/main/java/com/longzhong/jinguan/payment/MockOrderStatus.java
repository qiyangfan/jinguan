package com.longzhong.jinguan.payment;

/** 支付订单状态词汇表：库内取值与对外 JSON 一致；仓储 JPQL 内的字面量以本类为唯一出处锚点。 */
public final class MockOrderStatus {

  public static final String CREATED = "CREATED";
  public static final String PAID = "PAID";
  public static final String EXPIRED = "EXPIRED";

  private MockOrderStatus() {}
}
