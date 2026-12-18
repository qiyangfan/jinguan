# Tasks

## 1. 接收与聚合

- [x] 1.1 通用 usage/health envelope 与幂等。验证：kongming/muniu 双来源。
- [x] 1.2 聚合视图。验证：按来源/租户/subject。
- [x] 1.3 口径负向：LLM 只认 muniu。验证：kongming LLM 事件拒绝/丢弃，不双计。
- [x] 1.4 服务身份认证。验证：匿名 401/403。

## 2. 兼容与审计

- [x] 2.1 muniu UsageRow 零回归。验证：既有测试全绿。
- [x] 2.2 接收/失败审计。验证：可追责。
- [x] 2.3 原始事件保留/清理。验证：已聚合过期清理审计；未入账不删；账单可查。

## 3. 验收与独立运行

- [x] 3.1 权限负向与跨租户用例。验证：未授权 401/403，跨租户 404/不可见。
- [x] 3.2 审计断言。验证：每次写操作有审计记录；普通列表只读不写审计；敏感详情/导出按审计策略。
- [x] 3.3 独立运行/降级 smoke。验证：停掉管理面或其他仓，本服务核心流程不受影响；管理面停服仅局部不可用。
- [x] 3.4 契约与生成客户端。验证：OpenAPI/生成物无漂移；跨仓契约测试必跑（X-01）。
      验证(2026-12-18):X-01 harness 进 CI 必跑(catalog sha256 钉死),make check 契约零漂移(openapi/api-types 重导比对)全绿,三仓生成物核对与四端联调 2026-11-27 实证,main ac8b9fd 平台 CI 全绿。
      阻塞(2026-12-17):X-01 消费侧测试与三仓 CI 尚无共同版本结果；本仓 ingest 用例不能代替消费端验收。
- [x] 3.5 Greenfield 重置：删除/禁用旧控制数据与旧 spec 需求。验证：无兼容/双轨分支，旧端点/旧表不存在或只读历史。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 与 longzhong 聚合层 `docs/CONTROL-PLANE-PROJECT.md` 及 `docs/CONTROL-PLANE-BOUNDARY.md` 的对应 WP/边界表保持一致。

## 实施备注（2026-11-27）

- 多来源幂等/LLM 口径/健康分离/聚合清理已验；muniu UsageRow 零回归由既有 ingest 测试全绿证明；3.4 跨仓契约消费待联调。
