package com.longzhong.jinguan.policy;

import java.util.Set;

/** 策略包状态词汇表:PolicyPackage 生命周期取值,工厂与活跃判断统一引用。 */
public final class PolicyStatus {

  /** 生效中。 */
  public static final String ACTIVE = "ACTIVE";

  /** 全部合法状态。 */
  public static final Set<String> ALL = Set.of(ACTIVE);

  private PolicyStatus() {}
}
