# Tasks

## 1. 拓扑保存草稿保护

- [x] 1.1 在 `TopologyPage.test.tsx` 增加可控延迟保存测试：保存请求未完成时编辑草稿，先验证当前实现会清除脏状态或丢失新编辑。
- [x] 1.2 为提交 payload 固定草稿 revision，并只在 revision 未变化时清理脏状态或回填查询结果；验证新增回归测试通过且两种保存场景均符合 `topology-distribution` 规格。
- [x] 1.3 运行 `make check`，确认后端、前端、OpenSpec 与集成门禁全绿。

## 2. 告警通道兜底

- [x] 2.1 扩展告警集成测试，覆盖 Webhook 成功不发邮件、Webhook 失败后邮件成功、全部通道失败时事件只增加一次尝试；验证这些测试能暴露当前实现与规格的差异。
- [x] 2.2 按 `webhook → email` 实现优先级兜底；验证成功通道不被事件重试重复投递、失败日志不含凭证、现有单通道重试与 ack 测试通过。
- [x] 2.3 运行 `make check`，确认告警测试、`control-ha` strict 规格校验和全仓门禁通过。验证：`make check` 全绿，Maven verify、PostgreSQL 用例、25 项 strict OpenSpec 与前端门禁通过。

## 3. 浏览器续期单飞

- [x] 3.1 增加 API 401 与文件下载并发触发续期的测试，覆盖共享成功结果与共享失败结果；先验证当前多入口调用会触发多次 refresh。
- [x] 3.2 将启动恢复、API 重放和下载改为共用单飞续期入口；验证只发一次 `/auth/refresh`、各原请求最多重试一次，且既有登录/清态测试通过。
- [x] 3.3 运行 `make check`，确认类型检查、前端测试、构建与全仓门禁通过。验证：类型检查、lint、格式、66 项前端测试、构建、体积检查与 4 项 Playwright E2E 全绿。

## 4. 用量扣费入口收敛

- [x] 4.1 先在 `UsageFactsAttributionTest` 与 `UsageSettlementRecoveryTest` 增加回归断言，覆盖在线和恢复路径的 `usage:{id}`、USAGE reason、账本备注、幂等重放与欠费结果；运行对应 Maven 测试并确认新断言通过现状或准确暴露差异。
- [x] 4.2 在 ingest 模块新增窄结算服务，迁移在线与恢复路径共用的 debit 调用和幂等键生成；保留各自备注、计数、尝试、异常传播与恢复轮转。验证 `mvn -Dtest=UsageFactsAttributionTest,UsageSettlementRecoveryTest test` 通过。
- [x] 4.3 运行 `mvn test` 与 `make check`，确认资金不变量、幂等、Modulith、覆盖率和全仓门禁全绿。验证：`mvn test` 与 `make check` 全绿，包含资金/幂等测试、Modulith、覆盖率与 PostgreSQL 集成用例。

## 5. 响应式列表单源

- [x] 5.1 在 kongming 建立独立 OpenSpec 变更，将现有 `DataView` 双视图能力收编为宪法规定的共享 `DataList` 并补组件测试；验证组件测试、`pnpm typecheck` 与 `pnpm lint` 通过后再开始 jinguan 集成。（孔明 `2026-12-17-shared-data-list-standard` 3/3；`make web-check` 全绿）
- [x] 5.2 将通过审核的 `data-list.tsx` 同步到 jinguan，并迁移支付、价目、钱包流水、钱包用量和用量聚合列表；验证两仓组件文件 `cmp` 一致且列、行键与操作由单一声明驱动。
- [x] 5.3 增加/调整列表组件和页面测试；验证空态、加载态、数值格式及行操作正确，并在 375/768/1280 宽度和亮/暗主题检查无溢出、移动卡片布局符合宪法。
- [x] 5.4 运行 `cd web && pnpm typecheck && pnpm build` 与 `make check`，确认标准件同步、前端构建和全仓门禁通过。
