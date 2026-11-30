# Design: 用量明细补齐视觉 token

## Context

- muniu `UsageRow` 有 21 个字段，含 `VisionTokens`；`data-plane-metering-sink` 的
  “多模态 token 明细跨计量汇持久化”要求它穿过本地 SQLite、缓冲、远程计量汇与幂等重放。
- 锦官 `IngestUsageRow` 已镜像 21 字段并通过严格白名单；但 `usage_records` 只存
  prompt/completion/reasoning/cached，`VisionTokens` 在 `UsageRecordEntity` 构造时被丢弃。
- `/wallet/usage` 直接返回 `UsageRecordEntity`；WalletPage 只展示输入/输出 tokens。
- `ingest-metering` 的“用量明细留存”要求原始计费事实可对账，“账单查询”要求核对
  模型/token/费用；视觉 token 是 prompt 输入中的图像/视频子集，属于同一类 token 维度。

## Goals / Non-Goals

**Goals:**
- `vision_tokens` 从 wire 进入 `usage_records`，可查询、可对账、可展示。
- 保持金额、幂等与结算语义不变；变更纯追加。

**Non-Goals:**
- 不存 wire 的其余非计费字段；不做历史回填；不改计价/扣账。

## Decisions

1. **只补 vision，不扩成 wire 全量镜像。** `usage_records` 是“钱花在哪一行”的计费投影；
   已存四个 token 维度，vision 是第五个计费维度；Provider/RequestID/latency 等不是计费
   维度，继续省略。这样结构最小，也避免把明细表变成第二份 wire。
2. **`vision_tokens` 参与 `billingFactsEqual`。** 同 usage ID 的不可变计费事实应一致；
   vision 是事实的一部分。迁移默认 0；当前无生产存量，不做回填。若未来已有生产行，
   需先定兼容策略（回填不可能，只能选择不比较或加版本标记）。
3. **API/UI 直接暴露。** `/wallet/usage` 返回实体，新增字段自动进入 JSON；WalletPage
   在桌面表格和移动卡片各加一个视觉 token 位置，沿用标准件，不新造布局。
4. **迁移只追加。** 新 Flyway 版本 `ALTER TABLE usage_records ADD COLUMN vision_tokens
   BIGINT NOT NULL DEFAULT 0`；旧迁移不改。

## Risks / Trade-offs

- 旧行 vision=0 且无法回填：账单对旧多模态行只能显示 0；文档标注“迁移前数据缺失”。
- 幂等比较加入新字段：若存在迁移前存量且重投带非零 vision，会报冲突；当前无生产数据，
  迁移前先确认库内无多模态存量，或在实施时选择暂不比较（需在 change 记录决策）。
- UI 增加第五个 token 维度可能拥挤：桌面用紧凑列/提示，移动卡片用一行“视觉”；不重排
  既有列。

## Migration Plan

greenfield 追加列，旧行默认 0；无回填、无金额变化。回滚 = 回退代码与迁移（列可保留，
旧代码忽略）；不删除已写入的 vision 数据。

## Implementation Checks

- UI 只加 vision，不扩 reasoning/cached；完整 token 明细页另立 UI 切片。
- 生产迁移前确认 `usage_records` 无多模态存量；有则按任务 1.4 的兼容策略处理，不静默覆盖。