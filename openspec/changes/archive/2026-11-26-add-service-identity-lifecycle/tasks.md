# Tasks

## 1. 身份目录与开通

- [x] 1.1 服务/方向/client/roles/scopes/environment 目录。验证：覆盖双向；不含用户身份。
- [x] 1.2 每服务/方向独立 Keycloak client/role，最小权限。验证(2026-11-29)：运行手册记录 4 个机器 client 与 managed 越权/缺 scope 拒绝冒烟通过。
- [x] 1.3 密钥注入 env/secret store。验证：仓库/命令行/日志无长期密钥。

## 2. 轮换、吊销与本地

- [x] 2.1 短时 token + 双 secret 重叠轮换。验证(2026-12-18，真实 Keycloak/符节 realm + 锦官 managed 实测)：`POST /clients/{id}/client-secret` 触发轮换后 `GET .../client-secret/rotated` 持有旧值（重叠窗口成立）；窗口内新旧 secret 均可签发（grant 200）且两枚 token 均过锦官 `/ingest/usage` 200（轮换不停机）；`DELETE .../client-secret/rotated` 提前收口后旧 secret grant 401 invalid_client、新 secret 正常；token TTL 300s；演练后 secret 已复原原值并复验 200。
- [x] 2.2 吊销 client/role。验证(2026-12-18，真实 Keycloak/符节 realm + 锦官 managed 实测)：禁用 client 后新 grant 401 invalid_client（新 token 立即拒绝）；未到期旧 token 仍 200（离线验签，存活至 exp）、到期后 401（旧 token 到期失效）；锦官目录 `disabled:true` 时有效 token 立即 401「服务身份已吊销」，不等 Keycloak 与 token 过期；审计 `SERVICE_AUTH_REJECT`×2 与 `AUTH_FAILURE` 告警落库；注册/claim/上报共用同一 `ServiceAuthService` 认证入口与拒绝器，401/403 语义一致。
- [x] 2.3 本地 pre-shared localhost 限制。验证：远程拒绝；不进 managed。

## 3. 接入与验收

- [x] 3.1 注册/快照/命令/用量/只读 API 使用对应身份。验证：最小 scope；缺失 fail-closed。
- [x] 3.2 权限负向/审计。验证：401/403；吊销/拒绝可审计；无敏感值。
- [x] 3.3 独立运行/降级 smoke。验证：身份缺失核心流程 last-known；不注册/不上报。
- [x] 3.4 契约与生成客户端。验证(2026-12-17)：认证负向与锦官/孔明契约测试通过，OpenAPI 与生成物无差异；木牛主分支 CI 48750857289 通过。
- [x] 3.5 Greenfield 重置：删除长期密钥/共享 client。验证(2026-12-17)：无兼容/双轨——认证入口唯一（`ServiceAuthService` 双模式：managed Keycloak 短时 token / local 仅 loopback pre-shared 且须目录登记、fail-closed）；ingest 各控制器均经统一服务身份，无独立静态 token/长期密钥校验路径；负向（缺凭据 401、越权 403、服务不匹配 403、匿名快照 401）随锦官全量 `mvn -Popenapi verify` 通过。loopback pre-shared 为已声明的本地开发方式（local 模式显式配置），非生产兼容轨。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 是服务接入的身份前置；与 `docs/CONTROL-PLANE-PROJECT.md` §5/§8 及 `docs/CONTROL-PLANE-BOUNDARY.md` 认证表保持一致。

## 实施备注（2026-11-27）

- 服务身份目录/local loopback/scope 校验/吊销禁用/审计已验；2.1/2.2 于 2026-12-18 以真实 Keycloak（符节 realm）+ 锦官 managed 实例完成轮换与吊销演练收口（过程见本文件对应条目与 `docs/service-identity-runbook.md` §5）；3.4 契约检查已通过；3.5 于 2026-12-17 收口（唯一认证入口、无长期凭据通道、负向测试全过）。
