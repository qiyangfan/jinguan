# Proposal: usage-ingest-service-identity（计量 ingest 切服务身份）

## Why

`POST /ingest/usage` 仍只认静态 `jinguan.ingest.token`，而 muniu managed 只持有
Keycloak 服务身份（`control:usage`）。2026-11-27 X-01 冻结对齐了路径，但认证没有对齐：
生产 managed 下 muniu 的用量推送会 401，整批落本地缓冲反复续传，锦官拿不到用量；
静态 token 本身也是长期共享密钥，与统一服务身份模型冲突。

## What Changes

- `/ingest/usage` 认证改为服务身份：managed 走 Keycloak client credentials（scope
  `control:usage`），local pre-shared 仅回环；删除 `jinguan.ingest.token` 与
  `JINGUAN_INGEST_TOKEN`。
- 请求信封固定为 `{"source":"muniu","schema_version":1,"rows":[UsageRow]}`；
  `source` 必须为 muniu，认证服务必须为 muniu，`schema_version` 必须为 1，未知字段 400。
- 更新契约登记表、README、服务身份 runbook、测试与 muniu 端到端夹具。

## Non-goals

- 不改 `UsageRow` 字段、计费语义、幂等与结算责任分离。
- 不新建端点、不做双轨兼容；静态 token 直接退役。
- 不实现三仓契约 harness（已登记为独立缺口）。

## Capabilities

### Modified Capabilities

- `ingest-metering`：计量 ingest 的认证、信封与负向语义。

## Impact

锦官 `ingest`/`security`/配置/测试/文档；muniu `internal/control` 用量汇；
无数据迁移，无数据库结构变更。
