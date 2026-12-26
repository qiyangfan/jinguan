package com.longzhong.jinguan.entitlement;

import java.util.Set;

/** 套餐与绑定状态词汇表:套餐(Plan)与租户绑定(TenantPlanBinding)共用的生命周期取值, 实体工厂与活跃判断统一引用,不内联 "ACTIVE" 字面量。 */
public final class BindingStatus {

  /** 生效中。 */
  public static final String ACTIVE = "ACTIVE";

  /** 全部合法状态。 */
  public static final Set<String> ALL = Set.of(ACTIVE);

  private BindingStatus() {}
}
