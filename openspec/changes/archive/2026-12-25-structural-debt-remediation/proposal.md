# Proposal

## Why

全仓结构腐化审查（2026-12-25）识别出 10 类分期迭代累积的结构问题：限流过滤器误挂在 alerts 业务包、调度器各自手搓租约模板、Saga 类型分支堆叠在核心服务、ingest 状态集合以 SQL 字面量散落、投影读缓存与大事务耦合、支付状态判断依赖字符串魔法值、定价/主体/钱包管理操作缺变更原因审计、Saga 步骤与命令队列防线无引用保留、幂等/租约/引用键前缀字面量全库漂移、破窗审计未镜像跨域。修复目标是在不改对外行为与契约的前提下收敛结构，使新增场景沿现有路径扩展而非继续叠加分支。

## What Changes

- 新增 `ratelimit` 业务包，收编控制面限流/请求大小过滤器（自 alerts 包平移，逐行等价）；`ClientIps`、`FixedWindowRateLimiter` 下沉 `common`。
- `LeaseService.run` 收编全部 12 个调度器：租约申请/释放骨架统一，清理类任务只写业务体；时间单位统一秒。
- Saga 蓝图化：`SagaBlueprint` 接口 + `SagaBlueprints` 注册表 + `TenantOnboardBlueprint` 实现，`SagaService` 不再按类型堆叠分支；`SagaValidation.StartParams` 承载校验结果。
- ingest 查询参数化：`UsageRecordRepository` 的状态集合改绑定参数（JPQL `:settledStates` / native `:candidateStates`），状态常量收敛到 `UsageRecordService`。
- `ProjectionService.get()` 事务拆分：缓存读/落库改 `TransactionTemplate` 小事务，HTTP 抓取移出事务；落库显式 `save` 兜底（事务外脏检查不生效）。
- 支付状态收敛 `MockOrderStatus` 枚举，替代字符串魔法值判断。
- 管理操作审计补齐：定价增删改、主体 disable/enable、钱包手工借记/调整要求 `reason` 必填并落审计（`ChangeReason` 校验上限 512/1000）；`LedgerRefs`、`EntitlementKeys`、`DomainKeys` 统一键前缀字面量。
- Saga 步骤引用防线：`SagaCommandReferences`（command 包接口）+ `SagaStepCommandReferences`（saga 包实现），终态命令仍被步骤引用时拒绝清理并审计。
- 破窗审计解耦：`BreakGlassIssuedEvent` + `BreakGlassAuditMirror`（`@TransactionalEventListener(AFTER_COMMIT)`），security 不再直依 audit 落库。

## Capabilities

### New Capabilities

无（全部为既有能力的内部结构收敛，对外行为与契约不变）。

### Modified Capabilities

无 delta：限流 429/413/504+Retry-After、审计、Saga、资金写入路径的行为规格均未变化，主 specs 无需更新。

## Impact

- 65 个文件（59 改 / 13 增 / 3 删），净减约 100 行。
- 对外 HTTP/JSON 契约不变；数据库 schema 不变；唯一文档面变化 = openapi.json 补齐 `/admin/users/{subject}/disable|enable` 的 requestBody（实现早已要求 reason，属文档漂移修复）+ 前端 `api-types.gen.ts` 重新生成。
- 构建配置：openapi profile 增加 `<jmxPort>19001</jmxPort>`（默认 9001 与本机 OrbStack 冲突导致契约导出失败，文档停留在旧版）。
- 验证：`mvn test` 226 全绿；`mvn -Popenapi verify` BUILD SUCCESS；checkstyle 0 violations；复审子代理逐文件比对未发现高危缺陷。
