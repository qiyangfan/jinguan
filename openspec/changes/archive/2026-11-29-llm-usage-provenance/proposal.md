# Proposal: llm-usage-provenance（LLM 用量来源与计费边界）

## Why

控制面宪章与两家数据面的现行 spec 都写着“LLM token/费用只由 muniu 上报”。这不是普适
不变量，而是一个部署假设：kongming ADR-007（2026-09-26 修订）已把官方直连定为一等公民，
muniu 只是可选端点；kongming 的 compose 默认 `KM_AGENT_LLM_BASE_URL` 就是 dashscope。
kongming 的 LLM 用量只落本地 `sys_llm_usage`，`control/usage.py` 明确禁止把 token/cost
放进产品事件，而锦官 `UsageEventValidation` 又拒绝 kongming 的 `kind=LLM` 事件。结果：
直连部署下，锦官完全看不见这部分 LLM 用量；经 muniu 部署下，muniu 计费、kongming 不报，
才是“单一来源”。两条语义被混为一谈。

`/ingest/usage` 只认 muniu 作为**计费行**来源是对的（锦官能定价、能扣钱包）；但把这条
规则扩成“LLM 用量只能由 muniu 报”，会丢掉直连用量的观测、配额与统一视图，且与 ADR-007
冲突。本 change 把“计费”和“观测”拆开，不放开 `/ingest/usage`。

## What Changes

- **计费边界**：`POST /ingest/usage` 保持 muniu-only；`UsageRow`/金额/钱包/幂等不变。
- **观测通道**：`POST /ingest/events` 接受任何已认证服务身份上报 `kind=LLM` 的
  非计费用量事件；`source` 取认证主体；事件可选带 `model`；按
  `source/tenant/subject/model/metric/day` 聚合；不写 `usage_records`、不扣钱包、不产生账单。
- **生产方责任**：每个 LLM 调用只由一个生产方上报——经 muniu 的调用由 muniu 报计费行，
  直连调用由调用方报非计费事件；生产方必须按实际出口（`via=muniu|direct`）选择，默认不报，
  显式启用直连才报。对应 kongming/muniu 同名 change。
- **模型维度**：`usage_events`/`usage_daily_aggregates` 增加可选 `model`；`/admin/usage-aggregates`
  支持按 model 过滤；控制台可据此展示直连 LLM 用量（消费者，不改变计费）。
- **契约与宪章修正**：`ingest-metering` spec、`contracts/control-plane.md`、
  `CONTROL-PLANE-BOUNDARY.md`/`CONTROL-PLANE-PROJECT.md` 的用量口径改为
  “每个调用一个生产方；LLM 计费行只 muniu；直连 LLM 事件非计费可观测”。

## Non-goals

- **不做直连 LLM 的多生产者计费**：不新增定价、成本归属、钱包扣款、发票或对账。
- 不新增端点、不新开 Keycloak scope（复用既有 `control:usage`）；不放开 `/ingest/usage`。
- 不上报提示词/结果/凭据；不采集每 token 费用。
- 不重做控制台账单页；本 change 只保证数据/API 可用。

## Capabilities

### Modified Capabilities

- `ingest-metering`：LLM 计费来源与观测来源分离、模型维度、非计费事件。

## Impact

锦官 `usage_events`/日聚合 schema、校验、聚合、admin API、契约 schema/catalog、OpenAPI/类型；
kongming/muniu 同名 change 同步生产方与计费来源口径；共享控制面文档需修正“LLM 只由 muniu”
的表述。无钱包/账本/价格变更，无数据回填。

## 待决策（实施前闸门）

- 直连 LLM 用量是否最终要由锦官计费？若是，另立“多生产者定价/成本归属” change；
  本 change 只交付非计费观测，不做计费字段。
- `model` 之外的 `task/protocol` 是否要进统一视图？本 change 只加 `model`；task/protocol
  仍留在 kongming 本地，避免事件 schema 膨胀。