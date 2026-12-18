# Design

## Context

参见 `proposal.md` 的 Why。以下决策以当前仓库代码、相关测试、现有 OpenSpec 能力规格和隆中 `FRONTEND-CONSTITUTION.md` 为依据；实现仍须遵守根目录 `AGENTS.md` 的 Modulith、资金、契约与验证门禁。

关键现状：

- `web/src/pages/TopologyPage.tsx` 的保存 mutation 捕获当前草稿，但所有编辑控件在 `save.isPending` 时仍可操作；成功回调无条件清除 `dirty` 并刷新查询。现有页面测试覆盖加载成功与失败，没有覆盖保存期间继续编辑。
- `AlertDeliveryScheduler` 类注释写明“webhook 优先、邮件兜底”，实现却在 Webhook 成功后仍发送邮件；Webhook 失败时异常直接跳过邮件。事件只有一份状态和重试计数，任何后续通道失败都会让下一轮重发此前成功的通道。现有集成测试只覆盖 Webhook 单通道。
- `PaymentsPage`、`PricingPage`、`WalletPage` 的账本与用量区块、`UsagePage` 分别手写桌面列和移动卡片字段。前端宪法 Article 6 要求由单一列表定义驱动两种视图。当前 jinguan 没有共享 `DataList`；kongming 的双视图实现位于 `packages/ui/src/data-view.tsx`，但 `FRONTEND-CONSTITUTION.md` 和聚合同步脚本约定的是共享 `DataList`。
- `web/src/lib/api.ts` 只在 API 中间件内部合并 refresh；`auth-store.ts` 的启动恢复与 `control-api.ts` 的文件下载直接调用 refresh。既有会话测试只证明 API 请求之间单飞，没有覆盖跨入口并发。
- 在线和恢复结算都用 `WalletService.debit`、USAGE reason 与 `usage:{id}`，但在两个调用点重复拼装；它们在指标、尝试记录、异常传播、轮转和日志上的差异有业务意义，不能整体合并。

## Goals / Non-Goals

**Goals:**

- 防止拓扑保存响应覆盖提交后编辑。
- 让告警投递行为符合已写明的优先级兜底意图，重试状态与成功结果一致。
- 让浏览器内所有 refresh 入口共享单飞机制。
- 只抽取在线和恢复结算共同的扣费调用，不改变账本或两条处理路径的事务/异常策略。
- 落实前端宪法的响应式列表单源，并先修复标准件的跨仓归属与命名缺口。
- 对 23 种 GoF 模式逐项作适用性判断，避免为覆盖模式而增加框架。

**Non-Goals:**

- 不改外部 HTTP/JSON、数据库 schema 或部署依赖。
- 不将非计费事件并入账单，不改变逐行独立提交、幂等键、资金非负约束或用户锁。
- 不重写现有 Saga、命令队列、过滤器链、支付抽象或整套 UI。
- 不将清理任务统一成框架；当前没有数据量/耗时证据支持该项。

## Decisions

### 1. 拓扑草稿以版本号保护

每次草稿变更递增本地 revision；开始保存时固定 payload 与 revision。成功响应只在当前 revision 仍等于提交 revision 时清除脏状态并允许服务器数据回填。revision 已变化时保留本地草稿和脏状态，不让本次失效查询覆盖它。

**替代方案：** 保存期间禁用整页编辑。它实现简单，但当前页有大量分散控件，逐处锁定容易漏控且会阻断用户工作；版本保护范围更窄。

### 2. 告警继续使用单一事件状态，按固定顺序兜底

按 `webhook → email` 顺序尝试；Webhook 成功即结束本轮并标记事件已送达，失败时再试邮件。未配置 Webhook 时直接尝试邮件。任一通道成功即结束事件级重试；所有启用通道都失败时才增加一次事件重试次数。记录主通道失败日志，但不把凭证或载荷写入日志。

该选择以 `AlertDeliveryScheduler` 现有类注释为意图依据，并由新增规格固定。它避免引入 per-channel 数据库状态和迁移，也避免同一成功通道被事件级重试重复发送。

**替代方案：** 同时投递到所有启用通道。若产品语义确实要求广播，则必须改为逐通道成功状态与逐通道重试，不能继续用单一事件状态；当前代码注释不支持该语义，故本变更不采用。

### 3. refresh 单飞由公共会话入口负责

将“实际发起 refresh”与“共享进行中的 Promise”分开；对外提供的续期入口统一返回同一个 in-flight Promise，并在完成后清空。API 中间件、启动恢复和下载都调用这一入口。下载仍只重放原下载一次；API 的现有 401 熔断语义保持。

**替代方案：** 只在下载与 bootstrap 周围分别加单飞缓存。这会继续产生多个所有者，后续入口容易再次绕开保护。

### 4. 结算只共享扣费操作，不合并流程控制

新增 ingest 模块内的窄 `UsageSettlementService`，集中生成 USAGE debit 所需的 subject、cost、`usage:{id}` 与 `WalletService` 调用；将目前挂在 `IngestService` 上的 `usageRefId` 迁到该结算责任处。调用方传入既有备注，保留账本可见文本。

在线 ingest 继续逐行计数并将存储错误/幂等冲突传播给请求；恢复器继续先记恢复尝试、欠费时停止处理该用户剩余行、其他异常记失败并继续下一行。公共服务不接管异常分类、指标、恢复公平性或事务边界。

**替代方案：** 抽象统一的“整行结算模板/策略框架”。它会把两条路径刻意不同的重试与异常语义耦合起来，扩大资金变更面。

### 5. 响应式列表标准以宪法名称收敛

先在 kongming 建立共享 `DataList` 标准，将 `packages/ui/src/data-view.tsx` 现有的表格/卡片双形态能力适配为宪法规定的共享标准件，再将标准同步到 jinguan；随后迁移支付、价目、钱包流水、钱包用量和用量聚合列表。共用列定义负责标题、单元格渲染、数值声明和行键；页面仍负责数据查询、空/错误状态、破坏性确认与业务动作。数值桌面右对齐，移动按宪法使用标签上置布局。

**替代方案：** 在 jinguan 独立复制/重命名组件或只抽字段数组。前者违反双仓标准先改 kongming 的规则；后者不能单源驱动渲染与行操作。

### 6. GoF 23 种模式适用性审查

| 分类 | 模式 | 当前证据与决定 |
|---|---|---|
| 创建型 | Abstract Factory | 没有需要成族创建的相关对象；不引入。 |
| 创建型 | Builder | DTO/请求多为 record 或小型工厂；当前没有复杂分步构造不变量；不引入。 |
| 创建型 | Factory Method | Spring DI 与 `PaymentService` 的 provider 注册已承担创建/选择边界；没有条件分支堆叠实例化；不额外加工厂层。 |
| 创建型 | Prototype | 没有对象克隆或用户撤销历史需求；拓扑草稿是编辑快照，不等于原型模式扩展点。 |
| 创建型 | Singleton | Spring bean 生命周期已管理单例；不手写静态单例。 |
| 结构型 | Adapter | `PaymentProvider` 与服务只读客户端已隔离外部协议；保留现有适配边界。 |
| 结构型 | Bridge | 没有两组需独立扩展的抽象/实现维度；不拆层。 |
| 结构型 | Composite | 没有需要统一递归处理的树形对象；前端嵌套组件不构成模式需求。 |
| 结构型 | Decorator | Spring Web filter、事务代理已有框架支持；不增加手工装饰层。 |
| 结构型 | Facade | `WalletService` 等应用服务已提供业务入口；保持模块边界。 |
| 结构型 | Flyweight | 未发现对象数量/内存剖析证据；不做共享对象缓存。 |
| 结构型 | Proxy | JPA/Spring 代理已处理持久化和事务；不增加自定义代理。 |
| 行为型 | Chain of Responsibility | 请求过滤器链已存在；各过滤器职责不同，不合并成万能过滤器。 |
| 行为型 | Command | 控制命令有持久化队列、回执和重试，Saga 也引用声明式命令；保留。 |
| 行为型 | Interpreter | 没有用户可配置 DSL 或表达式语言；不引入。 |
| 行为型 | Iterator | Java 集合与流已足够；没有自定义遍历协议。 |
| 行为型 | Mediator | Saga 是显式业务编排，不代表需要通用中介对象；保持显式服务协作。 |
| 行为型 | Memento | 未要求拓扑多步撤销/历史回滚；保存 revision 只保护并发编辑。 |
| 行为型 | Observer | `PaymentPaidEvent` 与事务事件监听器解耦支付和钱包入账；保留。 |
| 行为型 | State | Saga 状态迁移已有 `SagaTransitions` 与规则判断；当前只有一种流程，分散步骤映射暂不通用化。 |
| 行为型 | Strategy | `PaymentProvider` 已是渠道策略入口；告警只有固定优先级两通道，不新增可插拔策略注册表。 |
| 行为型 | Template Method | 在线/恢复结算共享一条 debit 操作但批处理语义不同；用组合服务抽共同操作，不用继承模板。 |
| 行为型 | Visitor | 没有稳定的异构对象层级需要多种外部操作；不引入。 |

## Risks / Trade-offs

- [拓扑保存中的 revision 管理遗漏某类变更] → 所有草稿修改必须通过统一 mutation 入口，并用延迟响应测试验证。
- [告警实际运营期望是双通道广播] → 兜底决策来自现有类注释且会新增明确规格；实施前以此规格评审，若需广播则改成逐通道持久化状态，不混用当前模型。
- [DataList 上游标准命名或导入方式与现有 DataView 不兼容] → 先在 kongming 对齐共享组件路径、API 和测试，再同步 jinguan；不在本仓单边改标准件。
- [结算抽取意外改变账本备注、异常传播或事务] → 备注由调用方原样传入；新增测试覆盖在线、恢复、重放、欠费和异常路径；始终经 `WalletService`。
- [共享 refresh Promise 被错误清理或失败后残留] → 使用 `finally` 清理，并覆盖跨入口成功、失败和单次重放测试。

## Migration Plan

1. 不涉及数据库迁移；先完成规格对应的针对性回归测试。
2. 先处理拓扑保存与告警状态问题，再处理 refresh 与结算窄抽取。
3. 列表工作以 kongming 的共享 `DataList` 为前置；标准 API 和测试通过后同步到 jinguan，再迁移页面。
4. 每组完成后按仓库要求运行 `mvn test` 与 `make check`；前端改动另做 375/768/1280 宽度和亮/暗主题走查。
5. 回滚为应用版本回退即可；无持久化 schema 变更。
