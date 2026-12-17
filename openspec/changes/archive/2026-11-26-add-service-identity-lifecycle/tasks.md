# Tasks

## 1. 身份目录与开通

- [x] 1.1 服务/方向/client/roles/scopes/environment 目录。验证：覆盖双向；不含用户身份。
- [ ] 1.2 每服务/方向独立 Keycloak client/role，最小权限。验证：越权 scope 拒绝。
      阻塞(2026-12-17):需 Keycloak 管理环境创建并验证服务 client/role；未提供可操作 realm 与管理员授权。
- [x] 1.3 密钥注入 env/secret store。验证：仓库/命令行/日志无长期密钥。

## 2. 轮换、吊销与本地

- [ ] 2.1 短时 token + 双 secret 重叠轮换。验证：轮换不停机；旧 secret 窗口后失效。
      阻塞(2026-12-17):需真实 Keycloak 与部署 secret 注入环境演练轮换；本地测试不能证明外部凭据已轮换。
- [ ] 2.2 吊销 client/role。验证：新 token/注册/claim/上报 401/403；旧 token 到期失效。
      阻塞(2026-12-17):需真实 Keycloak 吊销 client/role 并观察已签发 token 过期行为；缺少 realm 与管理授权。
- [x] 2.3 本地 pre-shared localhost 限制。验证：远程拒绝；不进 managed。

## 3. 接入与验收

- [x] 3.1 注册/快照/命令/用量/只读 API 使用对应身份。验证：最小 scope；缺失 fail-closed。
- [x] 3.2 权限负向/审计。验证：401/403；吊销/拒绝可审计；无敏感值。
- [x] 3.3 独立运行/降级 smoke。验证：身份缺失核心流程 last-known；不注册/不上报。
- [ ] 3.4 契约与生成客户端。验证：认证负向纳入 X-01；OpenAPI/生成物无漂移。
      阻塞(2026-12-17):认证负向纳入 X-01 需消费者仓测试和三仓 CI；当前跨仓工作树未形成共同验收版本。
- [ ] 3.5 Greenfield 重置：删除长期密钥/共享 client。验证：无兼容/双轨，旧凭据不存在。
      阻塞(2026-12-17):需 Keycloak 与部署 secret store 确认旧凭据已撤销、服务已迁移；当前没有外部管理权限与环境证据。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 是服务接入的身份前置；与 `docs/CONTROL-PLANE-PROJECT.md` §5/§8 及 `docs/CONTROL-PLANE-BOUNDARY.md` 认证表保持一致。

## 实施备注（2026-11-27）

- 服务身份目录/local loopback/scope 校验/吊销禁用/审计已验；1.2 fujie 尚未创建机器 client，2.1/2.2 managed 轮换与吊销演练需 Keycloak 环境；3.4/3.5 跨仓与 legacy 匿名管子待双方 change。
