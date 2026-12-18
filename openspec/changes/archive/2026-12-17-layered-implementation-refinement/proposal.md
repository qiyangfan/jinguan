# Proposal

## Why

当前项目的主要优化机会不是“缺少设计模式”，而是少数流程在迭代中出现了职责分散或状态边界不完整：拓扑保存可能覆盖提交后继续编辑的草稿；告警投递实现与“Webhook 优先、邮件兜底”的代码注释不一致；多个页面分别维护桌面表格和移动卡片字段；会话续期的并发合并只覆盖 API 中间件；在线与恢复扣费重复拼装同一笔资金操作。它们分别带来数据丢失、重复/漏投、界面字段漂移、重复 refresh 轮换和资金代码漂移风险，适合按现有业务边界做小范围收敛。

本提案基于当前 `main` 工作树的代码、已有测试、OpenSpec 规格与隆中前端宪法核对。重点是修复已证实的状态竞态，并将重复职责收敛到明确的单一入口；不把 GoF 模式覆盖率当目标。

## What Changes

- 拓扑保存按提交时草稿快照发送；保存响应只可清理该快照对应版本的脏状态，期间产生的新编辑必须保留。
- 明确告警通道采用代码注释所述的有序兜底语义：启用 Webhook 时先发 Webhook，失败后再发邮件；仅当本轮所有可用通道均失败时消耗一次事件重试额度。
- 将浏览器内 refresh 单飞提升为所有入口共用的会话能力，覆盖启动恢复、API 401 重放和文件下载。
- 抽取窄范围的用量扣费操作组装入口，让在线 ingest 与后台恢复共用 subject、金额、`usage:{id}` 幂等键和 `WalletService` 调用；保留各自的接收计数、恢复轮转、异常传播与批处理策略。
- 将支付、价目、钱包流水、钱包用量和用量聚合页面的桌面/移动双份字段定义收敛到共享列表标准件；按前端宪法先在 kongming 对齐标准，再同步到 jinguan。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `topology-distribution`：保存进行中新增编辑时，草稿与脏状态不得被旧响应或查询刷新覆盖。
- `control-ha`：明确 Webhook 与邮件同时配置时的优先级、兜底和重试边界。
- `auth-session`：同一浏览器中的并发续期入口共用一次 refresh 请求。
- `control-console`：桌面表格与移动卡片由同一列定义驱动，保持字段与行操作一致。

## Impact

- 后端：`TopologyPage`；`AlertDeliveryScheduler` 与告警投递测试；`api.ts`、`auth-store.ts`、`control-api.ts`；`IngestService`、`UsageSettlementScheduler` 及用量结算测试。
- 前端：支付、价目、钱包流水、钱包用量、用量聚合页面与共享列表标准件。
- 跨仓依赖：宪法规定列表标准先在 kongming 建立并同步。现状是宪法称 `DataList`，kongming 内有 `packages/ui/src/data-view.tsx`，但没有宪法所称的共享 `DataList`；实施前须在 kongming 将现有双视图能力收编为宪法标准，或先裁定并同步标准名称/位置。
- 不改 HTTP/JSON 跨仓字段、数据库 schema、账本写入规则或支付契约；预计无需数据库迁移。
- 资金相关整理必须先新增/调整针对性测试，再实施；最终按仓库门禁运行 `mvn test`、`make check`，并完成前端三档宽度与亮暗主题走查。

## Non-goals

- 不为覆盖 23 种模式而引入抽象工厂、通用流程引擎、通用清理框架或继承式模板。
- 不泛化当前仅有一种业务流程的 Saga 步骤映射；不重写已有 Command、Observer、State、Adapter、Facade 或过滤器链。
- 不合并计费与非计费事件，不变更 `WalletService`、账本幂等键、不变量及逐行独立提交语义。
- 不在 jinguan 单边修改 `components/ui/` 或共享组件；不引入新运行时依赖。
