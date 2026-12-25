package com.longzhong.jinguan.saga;

import com.longzhong.jinguan.command.SagaCommandReferences;
import org.springframework.stereotype.Component;

/** 流程步骤引用查询实现:命令保留期清理前的僵尸引用防线。 */
@Component
public class SagaStepCommandReferences implements SagaCommandReferences {

  private final SagaStepRepository steps;

  public SagaStepCommandReferences(SagaStepRepository steps) {
    this.steps = steps;
  }

  @Override
  public boolean isReferenced(String commandId) {
    return steps.existsByCommandId(commandId);
  }
}
