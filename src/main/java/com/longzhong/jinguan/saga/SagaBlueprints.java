package com.longzhong.jinguan.saga;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 流程类型注册表:收敛类型分派,SagaService 不再硬编码类型白名单。 */
@Component
class SagaBlueprints {

  private final Map<String, SagaBlueprint> byType;

  SagaBlueprints(List<SagaBlueprint> blueprints) {
    this.byType =
        blueprints.stream().collect(Collectors.toMap(SagaBlueprint::type, Function.identity()));
  }

  SagaBlueprint require(String type) {
    SagaBlueprint blueprint = byType.get(type);
    if (blueprint == null) {
      throw new IllegalArgumentException("不支持的流程类型: " + type);
    }
    return blueprint;
  }
}
