package com.longzhong.jinguan.saga;

import com.longzhong.jinguan.command.SagaCommandReferences;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 流程步骤引用查询实现:命令保留期清理前的僵尸引用防线。 */
@Component
public class SagaStepCommandReferences implements SagaCommandReferences {

  private static final int QUERY_CHUNK_SIZE = 100;

  private final SagaStepRepository steps;
  private final ControlSagaRepository sagas;

  public SagaStepCommandReferences(SagaStepRepository steps, ControlSagaRepository sagas) {
    this.steps = steps;
    this.sagas = sagas;
  }

  @Override
  public Set<String> referencedIds(Collection<String> commandIds) {
    if (commandIds.isEmpty()) {
      return Set.of();
    }
    List<String> ids = List.copyOf(commandIds);
    Set<String> referenced = new HashSet<>(steps.findReferencedCommandIds(ids));
    for (int start = 0; start < ids.size(); start += QUERY_CHUNK_SIZE) {
      List<String> chunk = ids.subList(start, Math.min(start + QUERY_CHUNK_SIZE, ids.size()));
      for (ControlSagaEntity saga : sagas.findContextReferencing(chunk)) {
        String context = saga.getContextJson();
        for (String id : chunk) {
          if (context.contains(id)) {
            referenced.add(id);
          }
        }
      }
    }
    return referenced;
  }
}
