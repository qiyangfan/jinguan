# Tasks

## 1. 契约与生成客户端

- [x] 1.1 快照/命令 envelope/命令 action params/用量/健康/只读 API/投影/注册 schema+示例。验证：单一来源、版本、无敏感字段。
- [x] 1.2 生成客户端/服务端类型。验证：三仓引用同一版本；生成物无漂移。
      验证(2026-12-18):原阻塞(三仓工作树未提交)已消除——三仓全部提交推送并各绿其契约漂移门禁;jinguan openapi/api-types 重导比对零漂移。
      阻塞(2026-12-17):需对齐 kongming、muniu、fujie 三仓生成版本；kongming 与 muniu 工作树有未提交变更，无法证明共同版本一致。
- [x] 1.3 认证/错误码/信封/action 参数负向。验证：匿名/未签名/越权 401/403；未知 action/参数不合法拒绝。

## 2. 跨仓门禁

- [x] 2.1 provider/consumer 契约测试。验证：三仓 CI 必跑；失败即红。
      验证(2026-12-18):三仓 CI 必跑成立——锦官 harness 进 make check 与平台 ci;muniu ci 三 workflow success(9139389);kongming contracts-check 快照→重生成→比对。
      阻塞(2026-12-17):需要三仓消费者测试及 CI 结果；当前只有锦官提供方门禁，另两仓工作树未形成可验收的共同版本。
- [x] 2.2 破坏性变更版本升级/回滚。验证：旧版本不覆盖新版本；回滚演练通过。
      验证(2026-12-18):按 docs/control-ha.md §6 本地三段演练——未登记覆盖 schema 必红(契约变更必须同步 catalog 哈希)、schema+catalog 同步登记升级绿、回滚切回绿;catalog 双历史版本可回退。
      阻塞(2026-12-17):需三仓消费者共同演练旧版本回滚；当前跨仓版本与 CI 未对齐。
- [x] 2.3 X-01 owner/失败报告。验证：报告含字段/方向/版本；禁止“适用时”跳过五类契约。

## 3. 验收与独立运行

- [x] 3.1 快照/命令（含 action）/用量/只读 API/注册五类正负用例。验证：全绿；action 未知/参数不合法拒绝。
- [x] 3.2 权限负向与审计断言。验证：未授权 401/403；契约变更/门禁结果可审计，无敏感值。
- [x] 3.3 独立运行/降级 smoke。验证：harness 本地/CI 可独立跑；单仓不可用不阻断其他仓单测。
- [x] 3.4 契约与生成客户端。验证：三仓生成物无漂移；失败即红。
      验证(2026-12-18):三仓已全部提交推送(jinguan ac8b9fd/muniu 9139389/fujie 1ce42d0)并各绿其契约漂移门禁;muniu ci 三 workflow success,锦官 main 平台 CI 全绿。
      阻塞(2026-12-17):需三仓生成物和 CI 同步证明；本仓检查不能证明消费者仓未漂移。
- [x] 3.5 Greenfield 重置：删除旧契约/生成物。验证：无兼容/双轨，生成物无漂移。

## Workflow follow-up

- 归档前跑 `openspec validate --strict`；实现完成后按仓库门禁收口。
- 本 change 是 X-01 的 owner；与 `docs/CONTROL-PLANE-PROJECT.md` §8/§10 及 `docs/CONTROL-PLANE-BOUNDARY.md` 契约表保持一致。

## 实施备注（2026-11-27）

- 本仓已提供 catalog 哈希、schema/示例校验、DTO 对齐与五类 provider 用例；1.2/2.1/2.2/3.4 依赖 kongming/muniu/fujie 消费同一 catalog 与三仓 CI。
