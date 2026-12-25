package com.longzhong.jinguan.command;

/** 流程步骤对命令的引用查询;由 saga 模块实现,供命令清理前防僵尸引用。 */
@FunctionalInterface
public interface SagaCommandReferences {

  /** 是否仍有流程步骤引用该命令。 */
  boolean isReferenced(String commandId);
}
