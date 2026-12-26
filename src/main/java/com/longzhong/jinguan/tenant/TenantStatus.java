package com.longzhong.jinguan.tenant;

import java.util.Set;

/** 租户与成员状态词汇表:租户(Tenant)与成员(TenantMember)共用的生命周期取值, 工厂与活跃判断统一引用,不内联 "ACTIVE" 字面量。 */
public final class TenantStatus {

  /** 生效中。 */
  public static final String ACTIVE = "ACTIVE";

  /** 全部合法状态。 */
  public static final Set<String> ALL = Set.of(ACTIVE);

  private TenantStatus() {}
}
