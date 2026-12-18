# topology-distribution Specification

## Purpose
本 capability 定义渠道拓扑(供应商/模型路由/能力目录)的管理面运营与向数据面(muniu)的整包下发:管理端整包替换以事务校验保证引用完整与 key 不落明文;数据面读取已并入统一控制快照(control-snapshot,服务身份+签名)的 `topology` 节,旧匿名整包拉取端点 `GET /control/v1/topology` 已按快照 greenfield 重置删除。

## Requirements

### Requirement: 拓扑运营态(整包替换)

ADMIN 必须能 (MUST) 经 `PUT /admin/topology` 整包替换拓扑三件套(providers/model_routes/models),服务层在单事务内校验通过后 delete-all + insert-all;校验必须 (MUST) 拒绝:model_routes 为空、routes/models 引用不存在于本次提交 providers 的悬空引用、provider weight ≤ 0、JSON 列形状非法——拒绝时旧拓扑必须 (MUST) 原封不动。上游 key 只允许 (MUST) 以 env 引用名存储,绝不明文。

#### Scenario: 悬空引用拒绝

- **WHEN** 提交 routes 引用 providers 中不存在的 provider "ghost"
- **THEN** 400,拓扑保持原值;修正后重放成功且下次下发即含新拓扑

#### Scenario: 相同内容重放幂等

- **WHEN** 以与当前一致的三件套重复 PUT
- **THEN** 替换成功且内容寻址 ETag 不变(快照消费者条件请求自然短路)

### Requirement: 空拓扑快照语义

未录入拓扑时统一控制快照的 `topology` 节必须 (MUST) 返回空三件套(`providers:[]`、`model_routes:{}`、`models:[]`);muniu 侧应用校验拒绝空 routes 并保持文件源降级——「cluster 形态上线前先录入拓扑」为部署前置条件。

#### Scenario: 未录入空态

- **WHEN** 全新部署锦官后 muniu 首次拉取统一控制快照
- **THEN** `topology` 节为空三件套;muniu 拒绝应用保持文件源并告警,不发垃圾流量

### Requirement: 官方厂商预设目录

系统必须 (MUST) 内置官方厂商预设目录并经 `GET /admin/topology/presets` 暴露(ADMIN 角色,
响应形态 `{"presets":[ProviderPresetView]}`,snake_case)。每条预设必须 (MUST) 含
`name/display_name/adapter/base_url/env_suggestion/models/website/region/note`,且:
`adapter` 必须 (MUST) ∈ muniu 适配器支持集(openai/qwen/doubao/deepseek/moonshot/glm/
anthropic);`base_url` 必须 (MUST) 为厂商第一方 API 域名且 https;目录内 `name` 必须 (MUST)
唯一。预设目录必须 (MUST) 不收中转站/代理商端点。预设是录入建议而非运营态:
修改预设随代码发布,不提供运行时增删改。

#### Scenario: 预设适配器可控

- **WHEN** 管理端拉取预设目录
- **THEN** 每条预设的 adapter 均落在 muniu 七型支持集内,经表单回填后 `PUT /admin/topology`
  必然通过数据面适配器装配,不存在「预设引导出数据面不认识的 adapter」

#### Scenario: 非管理员不可见

- **WHEN** USER 角色 GET /admin/topology/presets
- **THEN** 403,与管理面其余端点同规

### Requirement: 拓扑管理页

前端必须 (MUST) 提供「渠道拓扑」管理页(ADMIN):供应商增删改 + 预设一键回填
(回填 name/adapter/base_url/env 建议/建议模型)、model_routes 与 models 结构化编辑、
`PUT /admin/topology` 整包保存;key 一律 (MUST) 只收 env 引用名,输入面绝不明文;
后端校验拒绝的 detail 必须 (MUST) 原样示人。

#### Scenario: 预设一键回填

- **WHEN** 运营在添加供应商对话框点击某官方厂商 chip
- **THEN** 表单回填该预设的 name/adapter/base_url 与 env 引用名建议,运营补入 weight
  后保存,整包 PUT 成功且拓扑下发即含新供应商

#### Scenario: 悬空引用软校验

- **WHEN** 运营删除仍被 model_routes 或 models 引用的供应商
- **THEN** 页面先行拦截并提示先清理引用(后端悬空引用 400 为权威兜底)

### Requirement: 保存期间保留后续拓扑编辑

拓扑保存 MUST 绑定提交时的草稿快照；保存期间产生的新编辑 MUST 保持未保存状态，且 MUST NOT 被该次保存响应或随后查询结果覆盖。

#### Scenario: 保存请求期间继续编辑

- **GIVEN** 管理员提交拓扑后，在请求完成前继续修改草稿
- **WHEN** 原保存请求成功并触发拓扑重新查询
- **THEN** 新修改仍显示在草稿中，未保存提示仍可见，且只有再次保存后才被清除

#### Scenario: 保存期间没有新增编辑

- **GIVEN** 管理员提交拓扑后没有继续修改草稿
- **WHEN** 保存成功并重新查询已保存拓扑
- **THEN** 草稿与服务器状态一致，未保存提示清除
