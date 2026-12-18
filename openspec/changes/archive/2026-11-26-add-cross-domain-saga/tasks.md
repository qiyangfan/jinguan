# Tasks

## 1. 状态机与执行

- [x] 1.1 流程/步骤模型与状态机。验证：正常/超时/失败/幂等。
- [x] 1.2 管理步骤 + 声明式服务命令。验证：服务校验/执行/写自己的数据。
- [x] 1.3 逆序补偿/幂等/manual-blocked。验证：失败补偿、补偿失败告警。

## 2. 边界与可见性

- [x] 2.1 命令枚举/action schema/version/拒绝任意 SQL/配置写。验证：未知 action 或参数不合法 400/拒绝。
- [x] 2.2 控制台流程/步骤/pending/failed/compensated。验证：e2e/审计。
- [x] 2.3 服务宕机停在 pending/blocked。验证：不代写服务配置；恢复后继续/补偿。
- [x] 2.4 流程保留/清理。验证：完成/关闭后清理审计；未关闭 blocked 不删；审计不删。

## 3. 验收与独立运行

- [x] 3.1 权限负向与跨租户用例。验证：未授权 401/403，跨租户 404/不可见。
- [x] 3.2 审计断言。验证：管理写/命令/补偿可追责；无敏感值。
- [x] 3.3 独立运行/降级 smoke。验证：停锦官/停服务不产生跨库写或悬挂成功。
- [x] 3.4 契约与生成客户端。验证：OpenAPI/生成物无漂移；跨仓契约测试必跑（X-01）。
      验证(2026-12-18):X-01 harness 进 CI 必跑(catalog sha256 钉死),make check 契约零漂移(openapi/api-types 重导比对)全绿,三仓生成物核对与四端联调 2026-11-27 实证,main ac8b9fd 平台 CI 全绿。
      阻塞(2026-12-17):X-01 消费侧测试与三仓 CI 尚无共同版本结果；本仓 saga 测试不能代替消费端验收。
- [x] 3.5 Greenfield 重置：删除/禁用旧分步/手工补偿路径。验证：无兼容/双轨，旧端点/表不存在。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 与 longzhong 聚合层 `docs/CONTROL-PLANE-PROJECT.md` 及 `docs/CONTROL-PLANE-BOUNDARY.md` 的对应 WP/边界表保持一致。

## 实施备注（2026-11-27）

- 流程状态机/补偿/blocked/清理已验；3.4 跨仓契约消费待联调。
