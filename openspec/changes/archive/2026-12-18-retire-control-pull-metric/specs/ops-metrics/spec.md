# Spec Delta

## REMOVED Requirements

### Requirement: 拉取型管子的活性可见
**Reason**: 两根拉取型下发端点已于 2026-12-17 全量退役(价目、拓扑、吊销名单统一由 S-1 控制快照投影下发),承载该需求的 `jinguan_control_pull_total` 指标、预建序列与两个 `*IngressController` 已删除。
**Migration**: 快照下发链路的活性可观测由控制快照契约(版本/ETag/签名)与既有 `http_server_requests_*`(status 维度)承担;`LegacyControlIngressResetTest` 负向钉住退役语义。

### Requirement: 故障轮次禁止计入拉取活性
**Reason**: 承载指标 `jinguan_control_pull_total` 已随拉取端点退役,「故障轮次不计数」的约束对象不复存在。
**Migration**: 故障形态的可读性由既有 `http_server_requests_*`(status 维度)承担,无需替代指标。

### Requirement: 拉取计数时点同口径
**Reason**: 两根 `*IngressController` 已删除,计数时点约束失去对象。
**Migration**: 控制快照的计数与幂等口径见 `snapshot` capability 与 `contracts/control-plane.md`。

## MODIFIED Requirements

### Requirement: 采集端点的信任前提与演进登记

`/actuator/prometheus` 必须 (MUST) 匿名可读、依赖部署侧网络隔离(发布形态仅绑定 `127.0.0.1`,不发布公网);该前提独立于服务身份体系成立,不随控制端点的认证收口而改变。多主机/跨网段部署立项时,采集面的入口隔离或认证必须 (MUST) 先落地。

#### Scenario: 现网绑定不外露
- **WHEN** 以仓库 `docker-compose.yml` 起服
- **THEN** 指标端口只在本机回环可达(`127.0.0.1:8090`),跨网段采集需另行部署且先补认证
