package com.longzhong.jinguan.alerts;

import java.util.Set;

/** 告警事件状态词汇表:告警投递与确认的生命周期取值(AlertEventEntity 状态机 + 保留清理的 终态集合统一引用)。 */
public final class AlertStatus {

  /** 待投递。 */
  public static final String PENDING = "PENDING";

  /** 已投递到渠道。 */
  public static final String DELIVERED = "DELIVERED";

  /** 投递重试超限失败。 */
  public static final String FAILED = "FAILED";

  /** 已人工确认(终态)。 */
  public static final String ACKED = "ACKED";

  /** 终态集合:保留任务只清理终态行。 */
  public static final Set<String> TERMINAL = Set.of(DELIVERED, FAILED, ACKED);

  /** 全部合法状态。 */
  public static final Set<String> ALL = Set.of(PENDING, DELIVERED, FAILED, ACKED);

  private AlertStatus() {}
}
