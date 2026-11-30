# Design: 计量 ingest 切服务身份

## Context

锦官控制面已统一到服务身份：注册/快照/命令/事件/健康均经 `ServiceAuthService`，
managed 校验 Keycloak JWT（issuer/JWKS/`azp`/scope），local 仅回环 pre-shared。
唯一例外是 `/ingest/usage`，仍用静态 `jinguan.ingest.token`；muniu managed 的
`UsageSink` 却用控制面服务令牌推送，两端在 2026-11-27 X-01 冻结点上路径对齐、认证未对齐。

## Goals / Non-Goals

**Goals:**
- `/ingest/usage` 与其它控制端点共用一套认证、scope、审计与失败语义。
- 信封显式钉死，`source` 只能是 `muniu`，避免冒名与 LLM 双计。
- 删除静态共享密钥，减少轮换面。

**Non-Goals:**
- 不改行字段、扣账、幂等、待结算恢复。
- 不保留静态 token 兼容窗口（greenfield，无生产存量）。
- 不把 `/ingest/usage` 合并进 `/ingest/events`（行形态是计费事实，语义不同）。

## Decisions

1. **认证选服务身份，不签发长期静态 token。** 静态 token 无法绑定服务/scope、轮换要
   双方改配置，且与“managed 只用 Keycloak 短时凭据”的既有裁决冲突。`muniu-control`
   已在身份目录与 fujie realm 脚本中具备 `control:usage`。
2. **信封固定为 `source/schema_version/rows`。** muniu 已在发送该信封；锦官旧实现
   靠 Jackson 忽略未知字段才没报错。新实现用 `StrictJson` 显式白名单，`source` 必须
   为 `muniu`，且认证 principal 必须为 `muniu`，未知字段 400。
3. **行字段白名单从 record 组件反射生成。** `IngestUsageRow.FIELDS` 与 record 定义
   同源，避免手写清单漂移；新增字段必须同时改 record 与双方契约。
4. **muniu 用量汇复用控制面客户端。** `UsageSink` 改用 `control.Client.Post`，
   由客户端统一注入 `Authorization` 与 `X-Service-Id`；删除 `metering.IngestSink`
   这套重复的 HTTP/认证路径。

## Risks / Trade-offs

- 删除 `jinguan.ingest.token` 是配置破坏性变更：部署清单里的 `JINGUAN_INGEST_TOKEN`
  必须移除；本仓 greenfield，无存量调用方，两仓同一批提交。
- local 模式要求回环 + `X-Service-Id`：muniu 客户端此前未发该头，已由控制面客户端统一补齐。
- managed 真机验证依赖 Keycloak/fujie realm；本批以 local 模式与两端契约用例收口。

## Migration Plan

greenfield：两仓同步切认证与信封；无数据迁移。回滚 = 双方 revert 同一批改动；
不保留旧静态 token 入口。
