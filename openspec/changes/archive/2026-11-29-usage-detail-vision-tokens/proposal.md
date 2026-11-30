# Proposal: usage-detail-vision-tokens（用量明细补齐视觉 token）

## Why

muniu 的 `data-plane-metering-sink` 已把 `vision_tokens` 定义成跨计量汇必带的非负字段，
但锦官的 `usage_records` / `UsageRecordEntity` / `/wallet/usage` / WalletPage 只保留
prompt/completion/reasoning/cached 四个 token 维度，视觉 token 在持久化层被丢掉。
扣款金额 `CostCredits` 仍正确（muniu 已计入），但 `usage_records` 是争议对账的明细，
spec 要求“核对模型/token/费用”；对多模态行，token 明细无法解释扣款。其余被省略的
`Provider/RequestID/Stream/Estimated/latency` 不是计费维度，不能作为漏掉 vision 的理由。

## What Changes

- `usage_records` 追加 `vision_tokens BIGINT NOT NULL DEFAULT 0`；历史行默认 0。
- `UsageRecordEntity` 映射、`billingFactsEqual` 幂等比较、待结算候选原生查询同步。
- `/wallet/usage` JSON 增加 `visionTokens`；`openapi.json` 与 web 生成类型重新生成。
- WalletPage 桌面表格与移动卡片展示视觉 token（沿用现有 Table/MobileCard）。
- `ingest-metering` spec 的“用量明细留存/账单查询”显式包含 vision；契约登记表补持久化说明。

## Non-goals

- 不改变金额、计价、扣账、幂等键与结算责任分离。
- 不把 wire 的其余非计费字段（Provider/RequestID/Stream/Estimated/latency）加入明细。
- 不对历史行做 vision 回填（原始值已丢；默认 0 并在文档标注）。
- 不重做 WalletPage 的布局或新增独立账单页。

## Capabilities

### Modified Capabilities

- `ingest-metering`：用量明细与账单查询补齐视觉 token。

## Impact

锦官 Flyway 追加迁移、ingest 实体/仓储/API、WalletPage、OpenAPI/生成类型、测试与契约文档；
muniu 无需改代码（它已发送 `vision_tokens`）。无数据回填、无金额变化。