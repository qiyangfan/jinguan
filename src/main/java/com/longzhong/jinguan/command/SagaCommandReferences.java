package com.longzhong.jinguan.command;

import java.util.Collection;
import java.util.Set;

/** 流程步骤对命令的引用查询;由 saga 模块实现,供命令清理前防僵尸引用。 */
@FunctionalInterface
public interface SagaCommandReferences {

  /** 返回给定命令中仍被流程步骤或流程上下文引用的命令 ID。 */
  Set<String> referencedIds(Collection<String> commandIds);
}
