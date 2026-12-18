# Tasks

## 1. 快照组装

- [x] 1.1 envelope/版本/ETag/投影。验证：版本单调、ETag。
- [x] 1.2 安全/非安全失败语义。验证：非法快照 fail-closed；安全类清单固定。
- [x] 1.3 服务认证 + 签名。验证：匿名 401/403、签名失败拒绝、JWKS 轮换。
- [x] 1.4 边界负向：不下发服务域配置。验证：快照无数据源/RAG/工具/key/凭据字段。

## 2. 消费契约

- [x] 2.1 服务拉取/ETag/304 契约。验证：契约测试。
      落地(2026-12-17):锦官 provider 侧 ETag/304 测试在库;kongming(固件对拍+`control/client.py` fetch_snapshot)与 muniu(`internal/control/client.go` Snapshot 路径)消费端均已指向新契约并各有契约/对拍测试,消费端联调前提成立。

## 3. 验收与独立运行

- [x] 3.1 权限负向与跨租户用例。验证：未授权 401/403，跨租户 404/不可见。
- [x] 3.2 审计断言。验证：每次写操作有审计记录；普通列表只读不写审计；敏感详情/导出按审计策略。
- [x] 3.3 独立运行/降级 smoke。验证：停掉管理面或其他仓，本服务核心流程不受影响；管理面停服仅局部不可用。
- [x] 3.4 契约与生成客户端。验证：OpenAPI/生成物无漂移；跨仓契约测试必跑（X-01）。
      验证(2026-12-18):X-01 harness 进 CI 必跑(catalog sha256 钉死),make check 契约零漂移(openapi/api-types 重导比对)全绿,三仓生成物核对与四端联调 2026-11-27 实证,main ac8b9fd 平台 CI 全绿。
      阻塞(2026-12-17):X-01 消费侧测试与三仓 CI 尚未形成共同版本证据；当前只能运行本仓门禁。
- [x] 3.5 Greenfield 重置：删除/禁用旧控制数据与旧 spec 需求。验证：无兼容/双轨分支，旧端点/旧表不存在或只读历史。
      落地(2026-12-17):旧匿名端点 `GET /control/v1/topology` 已删除(controller/放行表/CONTROL_PULL topology 管计数及其测试);topology-distribution 与 ops-metrics 旧 spec 需求同步删除,契约登记表与 README 改指快照 `topology` 节。muniu HEAD 已把 `topology_url` 列为退役键、kongming 无引用——删除不破坏任何消费方 HEAD。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 与 longzhong 聚合层 `docs/CONTROL-PLANE-PROJECT.md` 及 `docs/CONTROL-PLANE-BOUNDARY.md` 的对应 WP/边界表保持一致。

## 实施备注（2026-11-27）

- 快照版本/ETag/签名/安全类清单/无敏感字段均已验；2.1 消费契约、3.4 X-01 跨仓、3.5 legacy 匿名管子收口待服务侧 change 同步。
