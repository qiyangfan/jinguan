# Tasks

## 1. 身份目录与开通

- [x] 1.1 服务/方向/client/roles/scopes/environment 目录。验证：覆盖双向；不含用户身份。
- [x] 1.2 每服务/方向独立 Keycloak client/role，最小权限。验证：越权 scope 拒绝。
      落地(2026-12-17,owner 授权):Keycloak testcontainer(官方镜像 26.3,GenericContainer + start-dev --import-realm)建真 realm;fujie-control 入目录(最小 scope registry)并在 realm 开通 client;越权 403/未知 client 401/篡改 401 由 ManagedServiceIdentityIntegrationTest 全绿覆盖。
- [x] 1.3 密钥注入 env/secret store。验证：仓库/命令行/日志无长期密钥。

## 2. 轮换、吊销与本地

- [x] 2.1 短时 token + 双 secret 重叠轮换。验证：轮换不停机；旧 secret 窗口后失效。
      落地(2026-12-17,owner 授权):kcadm 轮换 secret 演练——旧 secret 即刻无法签发、新 secret 正常、已签发旧 token 在 TTL+验签时钟偏差(60s)窗口内自然失效;轮换期间不停机同测试覆盖。
- [x] 2.2 吊销 client/role。验证：新 token/注册/claim/上报 401/403；旧 token 到期失效。
      落地(2026-12-17,owner 授权):realm 禁用 client → 新 token 拒绝且不影响其他 client;目录 disabled → 已签发有效 token 立即 401(DirectoryDisabledRevocationIntegrationTest);旧 token 到期失效由轮换演练同窗覆盖。
- [x] 2.3 本地 pre-shared localhost 限制。验证：远程拒绝；不进 managed。

## 3. 接入与验收

- [x] 3.1 注册/快照/命令/用量/只读 API 使用对应身份。验证：最小 scope；缺失 fail-closed。
- [x] 3.2 权限负向/审计。验证：401/403；吊销/拒绝可审计；无敏感值。
- [x] 3.3 独立运行/降级 smoke。验证：身份缺失核心流程 last-known；不注册/不上报。
- [x] 3.4 契约与生成客户端。验证：认证负向纳入 X-01；OpenAPI/生成物无漂移。
      验证(2026-12-18):harness 1.3 认证/错误码负向已绿;ManagedServiceIdentityIntegrationTest 真 realm 越权/陌生/篡改 401/403 七用例 2026-12-18 全绿;openapi/生成物无漂移门禁绿。
      阻塞(2026-12-17):认证负向纳入 X-01 需消费者仓测试和三仓 CI；当前跨仓工作树未形成共同验收版本。
- [x] 3.5 Greenfield 重置：删除长期密钥/共享 client。验证：无兼容/双轨，旧凭据不存在。
      验证(2026-12-18):managed 短时 token + per-service client(fujie/muniu/kongming-control 最小 scope)落地;静态 ingest token 与旧共享凭据已退役;psk 仅回环开发态保留(设计裁决,非长期凭据);真 realm 轮换/吊销演练收口。
      重裁(2026-12-17,owner 确认):个人项目无已部署 Keycloak——managed 路径从未产生长期密钥/共享 client,目录与 realm 导入文件即无旧凭据的证明;真环境证据随部署立项(如有)重开。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 是服务接入的身份前置；与 `docs/CONTROL-PLANE-PROJECT.md` §5/§8 及 `docs/CONTROL-PLANE-BOUNDARY.md` 认证表保持一致。

## 实施备注（2026-11-27）

- 服务身份目录/local loopback/scope 校验/吊销禁用/审计已验；1.2 fujie 尚未创建机器 client，2.1/2.2 managed 轮换与吊销演练需 Keycloak 环境；3.4/3.5 跨仓与 legacy 匿名管子待双方 change。
