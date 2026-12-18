# Proposal: 退役 control_pull 指标的规格滞留项

## Why

旧数据面拉取端点(`GET /control/v1/pricing`、`GET /control/v1/key-revocations`、`GET /control/v1/topology`)已于 2026-12-17/18 全量退役(价目、拓扑、吊销名单统一由 S-1 控制快照投影下发,见 `contracts/control-plane.md`),`jinguan_control_pull_total` 指标及其预建序列、`PricingIngressController`/`KeyRevocationsIngressController` 已随 merge `d130020` 删除。但主 spec `ops-metrics` 仍保留三个拉取计数需求与「`/control/v1/*` 匿名可读」的失真措辞,README 演进登记也仍登记已销项的「muniu 拉取认证头」。权威 spec 必须与实现一致。

## What Changes

- **REMOVED** 三个拉取计数需求:`拉取型管子的活性可见`、`故障轮次禁止计入拉取活性`、`拉取计数时点同口径`(承载它们的指标与端点已退役;快照下发链路的可观测由 `snapshot` 契约与既有 `http_server_requests_*` 承担)。
- **MODIFIED** `采集端点的信任前提与演进登记`:`/actuator/prometheus` 的回环绑定与匿名可读前提不变;删去「与 `/control/v1/*` 同一信任前提」及「数据面拉取加认证头」演进项措辞(控制端点已一律服务身份,拉取端点已退役)。
- README「演进登记」同步销项;无代码改动。

## Capabilities

### 修改
- ops-metrics
