# Design: LLM 用量来源与计费边界

## Context

**证据链**

- 控制面宪章：`docs/CONTROL-PLANE-BOUNDARY.md` 的“用量口径”与
  `docs/CONTROL-PLANE-PROJECT.md` §5.3 均写“LLM token/费用只由 muniu 上报；
  kongming 不重复上报”，并把“一个指标一个来源”列为不可越过边界。
- kongming：[ADR-007](https://github.com/qiyangfan/kongming/blob/main/docs/adr/007-introduce-muniu.md) 于 2026-09-26
  修订为“muniu 是可选端点，官方直连是一等公民”；`infra/docker-compose.yml` 的
  `KM_AGENT_LLM_BASE_URL` 默认指向 dashscope；`control/usage.py` 只上报产品事件并禁止
  token/cost 字段；LLM 用量只落本地 `sys_llm_usage`；`runtime-usage-reporting` spec
  同样要求“不向锦官上报 LLM token/费用”。
- 锦官：`UsageEventController/UsageEventValidation` 拒绝非 muniu 的 `kind=LLM` 与
  `llm.*` 指标；`usage_events` 的表注释却允许 `kongming | muniu`，`kind` 枚举含 `LLM`，
  说明事件 lane 最初就按多来源设计；但表中没有 `model` 维度，无法承载直连 LLM 的
  模型级观测。
- 计费行：`/ingest/usage` 的 `UsageRow` 是 muniu 的 21 字段计费事实，含 `CostCredits`；
  锦官用它扣钱包。kongming 直连没有成本字段，也没有锦官可定价的通道。

**结论**：宪章把“LLM 计费行只由 muniu 报”误写成“LLM 用量只能由 muniu 报”。前者成立，
后者与 kongming ADR-007 冲突。需要把计费与观测拆开，而不是放开 `/ingest/usage`。

## Goals / Non-Goals

**Goals**

- 直连部署下，锦官能看见 kongming 的 LLM 用量（按 source/tenant/model/token 聚合）。
- 保持 `/ingest/usage` 的 muniu-only 计费边界；不产生第二套钱包/账单。
- 每个 LLM 调用只由一个生产方上报；不双计。
- 事件 lane 与聚合有模型维度，供统一只读视图/配额使用。

**Non-Goals**

- 不做直连流量的定价、成本归属、扣款、发票、对账。
- 不新增端点/Keycloak scope；不把 `/ingest/usage` 变成通用 lane。
- 不上报提示词、结果、凭据；不追求逐 token 费用。

## Options Considered

1. **维持现状：拒绝 kongming LLM 事件。**
   - 优点：零改动、无双计风险。
   - 缺点：直连部署的 LLM 用量在锦官完全不可见；与 ADR-007 冲突；统一视图缺一块；
     用户无法解释直连成本。否决。
2. **事件 lane 多来源非计费 + model 维度（chosen）。**
   - 复用现有 `/ingest/events`、`UsageReporter`/outbox、幂等、认证、保留/聚合；事件 lane
     本来就不写钱包/账单，天然非计费；只加 `model` 维度与校验放行。
   - 成本：锦官 schema/聚合/API/契约/前端；kongming 生产方需上报直连事件。
   - 风险：双计需生产方按出口 gating；model 基数；事件量；均可控。
3. **新增独立的非计费 LLM usage rows lane。**
   - 优点：可带 model/task/protocol/latency 等完整本地维度。
   - 缺点：新端点、新表、新 outbox、新契约；与 events lane 职责重叠；对当前观测目标
     过度设计。否决不选。
4. **锦官只读服务投影（kongming read API 暴露 LLM 用量）。**
   - 优点：不复制数据、不动事件 lane；数据所有权最干净。
   - 缺点：只能展示，不能聚合/配额；需要第二套读路径与缓存；统一用量聚合仍需事件。
     作为备选保留，不用于本 change 的核心目标。
5. **立即做多生产者计费。**
   - 需要定价来源、成本归属、直连密钥/账单归属、退款/对账；当前没有产品需求。
     否决，登记为未来触发项。

## Decision

**计费**

- `/ingest/usage` 继续只接受 muniu 身份与 `source=muniu`；`UsageRow`、`CostCredits`、
  钱包、幂等、结算不变。
- `control:usage` scope 继续由锦官身份目录控制；不新增 scope。计费 lane 的 muniu-only
  由控制器校验（现有实现）；不依赖 scope 名称的语义。

**观测**

- `/ingest/events` 接受任何已认证服务身份的 `kind=LLM` 事件；`source` 取认证主体。
- 事件新增可选 `model`（≤128，trim；产品事件可为空）；按
  `source/tenant/subject/model/metric/day` 聚合。
- 非计费：不写 `usage_records`、不扣钱包、不产生账单；事件 lane 本身无 cost 字段。
- 幂等键保持 `(source, event_id, metric)`；新增模型维度不改变幂等键（同一 event/metric
  不应出现两个 model；如出现，以写入的第一条为准/冲突由生产者负责）。
- 保留/清理沿用原事件策略；模型维度不改变保留语义。

**生产方**

- 每个 LLM 调用只由一个生产方上报：经 muniu 的调用由 muniu 报 `/ingest/usage` 计费行；
  直连调用由调用方报 `/ingest/events` 非计费事件。
- kongming 在模型注册表/单模型配置中增加 `via=muniu|direct`（缺省 `unknown`）；
  agent 把实际出口写入用量记录，API 只为 `via=direct` 且显式开启
  `control.llm_usage_report` 的记录生成控制事件；缺省关闭，零回归。
- kongming 本地 `sys_llm_usage` 仍保留；控制事件只带 model/tokens/tenant/occurredAt，
  不带 prompt/result/credential/cost。eventId 用本地 usage 记录 ID，保证重投幂等。
- muniu 不改代码：它继续只报计费行；同名 change 只修正 spec 的“唯一来源”表述为
  “计费行唯一来源”。

**宪章修正**

- “一个指标一个来源”改为“每个调用一个生产方；总量必须按 source 展示，禁止把不同
  source 的 LLM 总量无标签合并”。
- 用量口径表：LLM 计费行 → muniu；直连 LLM 用量事件（非计费）→ 调用方；产品事件 →
  kongming；账单/对账 → jinguan。
- `CONTROL-PLANE-BOUNDARY.md`、`PROJECT.md` §5.3/§8 CP-02 与 `contracts/control-plane.md`
  需同步；不在任何单一仓的 OpenSpec 内自动完成，列入跨仓任务。

## Data Model

- `usage_events`：`model VARCHAR(128) NULL`；幂等键不变。
- `usage_daily_aggregates`：`model VARCHAR(128) NOT NULL DEFAULT ''`；唯一键改为
  `(source, tenant_key, subject, model, metric, usage_day)`。
- `UsageEventService.AggregateView`/admin API：增加 model；`/admin/usage-aggregates`
  增加可选 `model` 过滤。
- `usage-events.schema.json`：事件可选 `model`；`catalog.json` 哈希、
  `ControlContractHarnessTest`/示例同步。
- 产品事件 model 为空；直连 LLM 事件填 kongming 本地 model；muniu 计费行不在事件 lane。

## Risks / Trade-offs

- **双计**：生产方 gating + 默认关闭 + source/model 聚合 + 审计。若配置错（muniu 路由
  标成 direct），直连事件与 muniu 计费行会并存；总量按 source 展示可发现，计费不受影响。
- **事件量/基数**：LLM 每次调用一条事件；批量上限 500、outbox 上限、保留 90d；model
  基数受注册表约束。若量级超预期，再评估采样/聚合后上报（不在本 change）。
- **模型维度为空**：产品事件 model 为空；聚合唯一键含空串；旧数据默认空；不改变既有
  产品事件行为。
- **安全**：`kind=LLM` 放行给所有已认证服务；事件非计费，但仍写库/聚合；沿用服务身份、
  限流、审计、字段白名单；不接受 prompt/result/cost/credential。
- **未上报**：kongming 生产方 change 未上线前，直连用量仍不可见；本 change 只先把
  接收面/契约准备好；上线顺序建议 jinguan 接收面先行（兼容旧生产者），再 kongming 开启。
- **UI**：本 change 交付控制台用量页（消费 `/admin/usage-aggregates`），与 WalletPage 计费明细分开；页面可与接收面同批或紧随，不阻塞契约验收。

## Migration Plan

greenfield 追加列；旧事件 model 为空，旧聚合 model 为空串；唯一键重建；无回填。
kongming 默认不报，零回归；显式开启直连后才产生事件。回滚：接收面回退代码/列可保留；
kongming 关闭配置即可停止上报。计费 lane 完全不变。

## Cross-Repo

- 本 change 是 usage-events 契约的提供方（provider）；kongming/muniu 同名
  `llm-usage-provenance` change 为消费方/计费来源同步。
- 共享文档（`CONTROL-PLANE-BOUNDARY.md`/`PROJECT.md`）与 `contracts/control-plane.md`
  由本 change 的任务更新；三仓归档前互引。