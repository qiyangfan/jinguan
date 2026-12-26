# Proposal

## Why

2026-12-26 全仓结构复审查出的 9 条问题（1 缺陷 / 4 风险 / 3 细节 / 1 疑问）全部落为修复。上一轮 `2026-12-25-structural-debt-remediation` 收敛了结构形态，本轮是独立复审后的残留收口：命令队列调度查询缺索引、Modulith 门禁无模块声明没有牙、跨仓契约缺 schema 单源、创建键并发冲突误报 500、账本重放清锁边界、JWT 主类型内嵌、以及若干词汇/注释漂移。全部为内部质量修复，对外契约与行为不变。

## What Changes

- 数据库：新增 `V34__scheduler_query_indexes.sql`，为命令队列表补 `(status, claimed_at)` 与 `(status, finished_at)` 调度索引（`ControlCommandRepository` 查询形态对账）。
- Modulith：24 个业务包补 `package-info.java` + `@ApplicationModule(allowedDependencies=…)` 声明，AGENTS 依赖白名单变成机器门禁；新增 `ModulithDeclaredDepsTest` 断言声明全覆盖。
- 跨仓契约：三根管子（价目下发/拓扑/吊销拉取）补 json-schema（`pricing-view` / `topology-payload` / `key-revocations`），接入 `ControlContractTypesTest` 反射校验链，与 usage-events 同风格单源。
- 并发正确性：四个 create 入口（tenant/entitlement/policy/catalog）唯一键竞态由裸 `DataIntegrityViolationException` 500 改为 `saveAndFlush` + requiresNew 重读胜方 + `ConflictException`（409）；新增 `CreateKeyRaceConflictTest` 并发回归。
- 账本：`WalletService` 重放（replay）请求不再清除用户暂停标记（清锁只在真实入账路径发生）。
- 安全词汇：`JwtService.LoginUser` 内嵌类提升为独立 `security/LoginUser` record（Principal），11 个控制器同步 import。
- 词汇收敛：`AlertStatus`/`AuditResults`/`BindingStatus`/`PolicyStatus`/`ProjectionState`/`TenantStatus`/`InstanceHealth`/`MockOrderStatus.UNKNOWN` 枚举化，字符串魔法值清除；`AuditActions` 增 `TENANT_MEMBER_ENABLE`。
- 告警通道策略化：`AlertChannel` 接口 + Webhook/Email 两个实现（@Order 排序），调度器注入 `List<AlertChannel>`，去 if/else 通道分支。
- 快照安全段派生化：`SnapshotService` 按 section 名称集合过滤派生，删硬编码映射。
- 审计归档列名防线：`ControlBoundaryRulesTest` 从 Flyway 迁移文件解析列名与 `AuditRetentionService` INSERT 列清单比对。
- 用量清理批量化：`UsageEventRepository.deleteAggregatedBefore` `@Modifying` 批量删除替代逐行。
- schema 快照门禁：`SchemaSnapshotDocTest`（information_schema 生成 `docs/schema-snapshot.md`）+ `scripts/check-schema-snapshot.sh` 漂移门禁进 CI；V6 账本 UPDATE 在 `migration-guard-baseline.txt` 登记为一次性单位换算豁免。
- OIDC 超时可配：`connect-timeout-ms`/`read-timeout-ms` 从 `OidcProperties` 注入 `HttpClient`；application.yml 尾部注释露出全部调度间隔键及默认值。
- pom：cyclonedx 插件版本属性化 `<cyclonedx.version>`。
- 前端：TopologyPage 1217→832 行拆 `features/topology-draft/`（types/state/operations/convert/validate/presets + 5 测试）；`use-heuristic-page`/`use-mutation-feedback` 两个 hook 收编 11 页；`mono-id` 长 ID 组件；status-meta 合并 ENABLE_DISABLE 状态族；`money.ts` 十进制 BigInt 精确换算并删废弃函数；knip 收编死代码清理（`knip.jsonc` 豁免 ui 标准件与生成产物）；`httpErrorMessage` 兜底；`control-api` 类型收口；DataList 行操作菜单抽 `renderRowMenu`。

## Capabilities

### New Capabilities

无（内部质量修复，无新行为能力；schema 快照文档为运维文档面）。

### Modified Capabilities

无 delta：对外 HTTP/JSON 契约不变（409 冲突语义为错误路径收敛，正常路径行为不变）；数据库仅新增索引迁移；主 specs 无需更新。

## Impact

- 169 个文件（124 改 / 45 新增），含 1 个 Flyway 迁移、24 个 package-info、3 个契约 schema、2 个前端 hook 目录。
- 验证：后端 `mvn verify` 237 测试全绿（含 6 个 PG testcontainer 用例）；前端 tsc/vitest 134 测试/build 全绿；checkstyle/PMD/SpotBugs 零违规；CI 新增 schema snapshot drift gate。
- 构建：`pom.xml` 集中插件版本管理补 cyclonedx 属性；`ci.yml` backend job 增 schema 快照漂移门禁步骤。
