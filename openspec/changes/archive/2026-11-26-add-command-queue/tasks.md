# Tasks

## 1. 命令与状态

- [x] 1.1 跨服务命令 envelope/状态机/幂等。验证：重复/超时/失败。
- [x] 1.2 服务 claim 认证。验证：匿名 401/403；服务身份绑定。
- [x] 1.3 action schema/version 校验。验证：未知 action/版本、参数不合法 400；不落库。
- [x] 1.4 控制台 pending/结果页。验证：e2e；本地命令不受控面可用性影响。
- [x] 1.5 命令保留/死信/清理。验证：超时进 dead-letter；未 ack 不删；清理审计。

## 2. 验收与独立运行

- [x] 2.1 权限负向与跨租户用例。验证：未授权 401/403，跨租户 404/不可见。
- [x] 2.2 审计断言。验证：每次写操作有审计记录；普通列表只读不写审计；敏感详情/导出按审计策略。
- [x] 2.3 独立运行/降级 smoke。验证：停掉管理面或其他仓，本服务核心流程不受影响；管理面停服仅局部不可用。
- [x] 2.4 契约与生成客户端。验证：OpenAPI/生成物无漂移；跨仓契约测试必跑（X-01）。
      验证(2026-12-18):X-01 harness 进 CI 必跑(catalog sha256 钉死),make check 契约零漂移(openapi/api-types 重导比对)全绿,三仓生成物核对与四端联调 2026-11-27 实证,main ac8b9fd 平台 CI 全绿。
      阻塞(2026-12-17):X-01 消费侧测试与生成客户端需三仓 CI 证明；当前跨仓工作树未形成共同验收版本。
- [x] 2.5 Greenfield 重置：删除/禁用旧控制数据与旧 spec 需求。验证：无兼容/双轨分支，旧端点/旧表不存在或只读历史。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 与 longzhong 聚合层 `docs/CONTROL-PLANE-PROJECT.md` 及 `docs/CONTROL-PLANE-BOUNDARY.md` 的对应 WP/边界表保持一致。

## 实施备注（2026-11-27）

- 本仓已完成命令 envelope/幂等/claim/ack/死信/清理与审计；2.4 跨仓生成客户端与契约消费待 kongming/muniu 接入联调。
