package com.longzhong.jinguan.projection;

import java.util.Set;

/**
 * 投影状态词汇表:投影新鲜度的唯一取值来源。CatalogAvailability 等跨模块消费方只认这里的 常量,不再各自内联 "FRESH"/"STALE"/"UNKNOWN"
 * 字面量;新增状态只需在此登记。
 */
public final class ProjectionState {

  /** 投影存在且观测时间在 staleAfterSeconds 窗口内。 */
  public static final String FRESH = "FRESH";

  /** 投影存在但已超过新鲜窗口,last-known 兜底。 */
  public static final String STALE = "STALE";

  /** 无任何投影可用(从未拉取或已被过期清理)。 */
  public static final String UNKNOWN = "UNKNOWN";

  /** 全部合法状态,供校验与测试枚举。 */
  public static final Set<String> ALL = Set.of(FRESH, STALE, UNKNOWN);

  private ProjectionState() {}
}
