package com.longzhong.jinguan.registry;

import java.util.Set;

/**
 * 服务实例健康词汇表:注册中心实例新鲜度的唯一取值来源(以 lastSeenAt + staleAfterSeconds 窗口判定)。RegistryViewAssembler
 * 与消费方统一引用本类,不内联字面量。
 */
public final class InstanceHealth {

  /** 实例心跳在新鲜窗口内。 */
  public static final String ACTIVE = "ACTIVE";

  /** 实例心跳超窗,last-known 兜底展示。 */
  public static final String STALE = "STALE";

  /** 全部合法状态。 */
  public static final Set<String> ALL = Set.of(ACTIVE, STALE);

  private InstanceHealth() {}
}
