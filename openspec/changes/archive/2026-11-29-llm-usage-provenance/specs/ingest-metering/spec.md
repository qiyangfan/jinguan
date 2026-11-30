## MODIFIED Requirements

### Requirement: 跨产品用量接收

控制面 SHALL 接收 kongming 与 muniu 的用量事件，带 source/tenant/subject/entitlement
维度；幂等键 SHALL 防重复接收与聚合；muniu 既有 UsageRow 契约 SHALL 保持不变；LLM **计费行**
SHALL 只由 muniu 上报；直连 LLM 用量 MAY 由已认证生产方以 `kind=LLM` 非计费事件上报，
每个 LLM 调用 SHALL 只由一个生产方上报（经 muniu 的调用由 muniu 报，直连由调用方报），
控制面 SHALL NOT 从此类事件扣费。

#### Scenario: kongming 上报

- WHEN kongming 推送产品事件
- THEN 按 source/tenant 聚合，幂等

#### Scenario: muniu 零回归

- WHEN muniu 推送既有 UsageRow
- THEN 行为与变更前一致

#### Scenario: 拒绝双计

- WHEN 同一 LLM 调用经 muniu 路由
- THEN 只由 muniu 报计费行，调用方不报该调用的 LLM 事件
- AND 直连 LLM 调用只由调用方报非计费事件，不产生计费行

## ADDED Requirements

### Requirement: LLM 用量事件与模型维度

控制面 SHALL 接受已认证生产方的 `kind=LLM` 用量事件作为非计费观测；事件 SHALL 可选带
`model`，按 source/tenant/subject/model/metric/day 聚合；SHALL NOT 写入 usage_records、
钱包或账单；SHALL NOT 接受提示词/结果/凭据；source SHALL 为认证服务主体。

#### Scenario: 直连 LLM 事件

- WHEN 已认证的直连生产方上报 kind=LLM 事件
- THEN 事件落库并聚合，不写计费行/钱包

#### Scenario: 模型维度

- WHEN 同一租户/指标下出现多个 model
- THEN 聚合按 model 分桶，接口可按 model 过滤

#### Scenario: 计费隔离

- WHEN 任意生产方上报 LLM 事件
- THEN 不产生 usage_records、不扣钱包、不生成账单