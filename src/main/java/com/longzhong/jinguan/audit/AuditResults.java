package com.longzhong.jinguan.audit;

import java.util.Set;

/** 控制面审计结果词表:record(...) 第 8 参的合法取值。审计行按结果过滤/统计, 字面量收敛到一处,新增结果值必须先入此词表并评估查询与展示面。 */
public final class AuditResults {

  /** 操作成功完成。 */
  public static final String SUCCESS = "SUCCESS";

  /** 操作被拒绝(权限、校验、限流、幂等冲突等未达业务执行)。 */
  public static final String DENIED = "DENIED";

  /** 操作已执行但失败(业务异常、下游错误)。 */
  public static final String FAILED = "FAILED";

  /** 全部合法结果值。 */
  public static final Set<String> ALL = Set.of(SUCCESS, DENIED, FAILED);

  private AuditResults() {}
}
