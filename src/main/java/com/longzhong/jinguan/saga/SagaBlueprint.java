package com.longzhong.jinguan.saga;

import java.util.List;
import java.util.Map;

/** 流程类型目录:每种跨域流程注册一个实现,声明参数校验与步骤编排; 新增流程类型沿目录扩展,SagaService 主流程不新增分支。 */
interface SagaBlueprint {

  /** 流程类型标识(对外契约,如 tenant_onboard)。 */
  String type();

  /** 校验类型专属启动参数;不通过抛 IllegalArgumentException。 */
  SagaValidation.StartParams validate(Map<String, Object> params);

  /** 按序生成该流程的步骤定义;seq 从 1 连续递增。 */
  List<SagaStepEntity> steps(
      SagaValidation.StartParams validated, String sagaId, SagaContextCodec codec);
}
