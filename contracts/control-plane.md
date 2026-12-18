# 锦官 ↔ 木牛 控制面契约登记表(单源)

> 本表是跨仓契约问答的**唯一事实源**(openspec capability `control-plane-contracts`)。
> 变更纪律:任何管子的字段/形态变更必须双方 change 同步,两仓 HANDOFF 互引留痕;
> 聚合层 `../scripts/contract-consistency.sh` 报红的字段级漂移须在任一侧归档前修复。
> 金额单位全局统一:**credit(1 credit = 本位币 1e-9,整数,零浮点)**。
> 契约文件信封:升级 springdoc 3 后 `openapi.json` 为 **OpenAPI 3.1**(2026-10-18,upgrade-tech-stack);
> 字段零漂移经新旧五组对照实证(路径集/schema 集/operationId/属性名/$ref 全等),消费方
> (muniu 对齐脚本、前端 openapi-typescript)解析不受影响,前端生成类型 diff 为零。

## 管子一览

| # | 管子 | 端点 | 方向 | 形态权威方 | 状态 |
|---|---|---|---|---|---|
| 1 | 价目下发 | `GET /control/v1/pricing` | 锦官 → muniu | 锦官 `openapi.json` `PricingView`/`PricingEnvelope`(springdoc 导出 + CI 漂移门禁) | ✅ 已实现,双端联调 |
| 2 | key 吊销快照 | `GET /control/v1/key-revocations` | 锦官 → muniu | 锦官 `openapi.json`(匿名端点,响应内联构造) | ✅ 已实现,吊销 502→401 联调实证 |
| 3 | 用量上报 | `POST /ingest/usage` | muniu → 锦官 | **muniu** `UsageRow` JSON 序列化(产生方为准,Go 无 tag = PascalCase);信封与认证由锦官契约钉死 | ✅ 已实现,服务身份,契约测试钉死 |
| 4 | 拓扑下发 | 统一控制快照 `GET /control/v1/snapshot` 的 `topology` 节 | 锦官 → muniu | 锦官 `openapi.json` `TopologyPayload`/`ProviderDef`/`RouteCandidate`/`CapabilityDef`/`KeyRef` | ✅ 已实现(control-snapshot 统一快照;旧匿名端点 `GET /control/v1/topology` 已按 greenfield 重置删除) |

## 管子 1:价目下发

- 响应形态:`{"pricing":[PricingView]}`(`PricingEnvelope`);`PricingView` 字段(snake_case,9):
  `alias, source, currency, input, cached_input, output, timezone, time_windows, updated_at`
- 金额:input/cached_input/output 为 **credit 十进制字符串**(scale 9 去尾零,0→"0";`PricingService.creditsToDecimal` ↔ muniu `ParsePrice` ≤9 位)。
- 双端锚点:锦官 `PricingIngressController.java` / `PricingService.java`;muniu `internal/admin/pricing.go` `ParsePricingRecord`(管理面与控制面拉取同一解析器)、`cmd/muniu/main.go` 拉取循环(60s,失败保持)。
- 认证:匿名 + 网络隔离(双方登记演进项:拉取认证头)。

## 管子 2:key 吊销快照

- 响应形态:`{"version":int64,"revoked":["key_id",...]}`,**全量快照**(非增量),version 单调(muniu 仅应用 version ≥ 本地),空态 `{"version":0,"revoked":[]}`。
- 名单语义:终态吊销(`key_revocations`)∪ 欠费停服用户名下全部绑定 key;排序确定性(TreeSet)。
- 双端锚点:锦官 `KeyRevocationsIngressController.java`(响应构造)/`KeyRevocationService.java`(insert+水位单事务);muniu `internal/auth/auth.go`(版本单调防回退、默认 60s、失败保持上一次快照并告警)。
- 收敛窗口 = muniu 拉取间隔(有界可配,联调实证 3s 配置下吊销 502→401)。

## 管子 3:用量上报(ingest 行形态 = 显式契约)

- 请求形态:`{"source":"muniu","schema_version":1,"rows":[IngestUsageRow...]}`,muniu 服务身份 Bearer(Keycloak `control:usage`;local pre-shared 仅回环),`source` 必须为 muniu;行字段 **PascalCase**(muniu Go 结构体无 json tag 的默认序列化),与 muniu `internal/store/store.go` `UsageRow` 逐字段对齐(21):
  `ID, RequestID, TenantID, APIKeyID, Provider, ModelAlias, UpstreamModel, Stream, Status, ErrorClass, PromptTokens, CompletionTokens, ReasoningTokens, CachedTokens, VisionTokens, Estimated, CostCredits, Currency, LatencyFirstTokenMs, LatencyTotalMs, CreatedAt`
- 语义锚点:`CostCredits` 整数 credit;`CreatedAt` UTC RFC3339;`Status ∈ {ok, error, client_cancel}`;行幂等键 `usage:{ID}`;断网整批落 muniu `metering_buffer` 按序续传。
- **明细投影**:`usage_records` 持久化 prompt/completion/reasoning/cached/vision 五个 token 维度及 CostCredits 等不可变计费事实,`/wallet/usage` 返回该投影供争议对账;Provider/RequestID/Stream/Estimated/latency 等非计费字段不持久化。`vision_tokens` 为 prompt 输入中的图像/视频子集,历史行与非视觉请求默认 0。
- **接收与结算责任分离(recover-pending-usage-settlement,2026-10-02)**:2xx = 该批需要处理的用量已可靠落库(结算可以暂缓),不表示全部已扣款;存储失败或同 ID 不同不可变计费事实 → 非 2xx(muniu 续传重试)。欠费行留存为待结算事实(`skipped_insufficient`/`pending` 投影),充值后由锦官侧 `UsageSettlementScheduler`(单实例周期恢复,默认 30s)补扣——**不依赖 muniu 重投业务欠费行**;`IngestResult` 六计数形态不变,后台恢复不计接收指标。
- 双端锚点:muniu `internal/control/usage.go` `UsageSink`(产生方,2xx 即结束运输重试;服务身份与 `X-Service-Id` 由控制面客户端统一注入);锦官 `IngestUsageRow.java`(逐字段镜像)/`IngestController.java`(服务身份 + source 校验 + 严格字段白名单)/`IngestService.java`(逐行先可靠预留再进唯一资金通道,refId 幂等)/`UsageSettlementScheduler.java`(待结算恢复)。
- **新增计量字段流程**:muniu UsageRow 加列 → 本表先行更新(双方 change)→ 锦官 record 同步 → 脚本双绿 → 归档。

## 管子 4:拓扑下发(已并入统一控制快照)

- 快照 `topology` 节形态:`TopologyPayload`(providers/routes/capabilities;`ProviderDef` 含 `key` = env 引用名,**绝不明文**;详见 `openapi.json` components schema)。
- 条件请求:快照 envelope ETag = 内容哈希双引号,`If-None-Match` 304 原样重签;空态为空三件套;损坏/不完整快照 muniu 侧拒绝保持旧快照。
- 双端锚点:锦官 `SnapshotController`/`SnapshotService`(topology 节,`PUT /admin/topology` 整包替换);muniu `internal/control/client.go`(统一快照拉取) + `internal/proxy/topology.go` 原子热替换;旧匿名端点 `GET /control/v1/topology` 与 muniu `topology_url` 配置键均已退役。

## 一致性校验

聚合层脚本(不入仓):`../../scripts/contract-consistency.sh` —— 三组字段名级比对:

1. muniu `UsageRow` 结构体字段 ↔ 锦官 `IngestUsageRow.java` record 字段;
2. `openapi.json` `PricingView` properties ↔ muniu `internal/admin/pricing.go` 源码;
3. 吊销快照键名(`version`/`revoked`)双端在位。
职责边界:只抓字段名级漂移,不验语义;报红人工复核。

## 控制面 S0 契约(X-01,2026-11-27 冻结)

> **单一来源**:`src/main/resources/contracts/control-plane/` 下的 JSON Schema 与示例;
> `catalog.json` 给出每个契约的版本与 sha256。kongming/muniu 以该目录与哈希复现同一契约
> 基线,任何字段/方向/错误码变更都先改这里再改消费端。
> **Owner**:jinguan(X-01);失败报告须含字段、方向(provider/consumer)、契约版本与期望/实际。
> **门禁**:`mvn -Dtest=ControlContractHarnessTest test` 必跑;禁止以「适用时」跳过快照/命令
> (含 action)/用量/只读 API/注册五类契约。破坏性变更升版本并双方同步后才可合并。

| # | 契约 | 文件 | 锦官端点/方向 | 消费方 |
|---|---|---|---|---|
| S-1 | 控制快照 | `snapshot.schema.json` | `GET /control/v1/snapshot` → 服务 | kongming/muniu |
| S-2 | 命令 envelope/回执 | `command-envelope.schema.json`、`command-ack.schema.json` | `POST /control/v1/commands/claim`（响应为 envelope 数组）、`POST /control/v1/commands/{id}/ack` → 服务 | kongming/muniu |
| S-2a | 命令 action params(独立版本) | `command-actions/*.schema.json`(`x-action`/`x-version`) | 提交/claim/执行共用 | kongming/muniu |
| S-3 | 用量/健康事件 | `usage-events.schema.json`、`health-event.schema.json` | 服务 → `POST /ingest/events`、`POST /ingest/health` | kongming/muniu |
| S-4 | 服务注册/心跳 | `service-registration.schema.json`、`service-heartbeat.schema.json` | 服务 → `POST /control/v1/registry/register`、`POST /control/v1/registry/heartbeat` | kongming/muniu |
| S-5 | 服务只读投影 | `service-read-projection.schema.json` | 服务提供 `GET {base}/service/v1/read-projection` → 锦官消费 | kongming/muniu |

**S-3 用量口径**:每个 LLM 调用只有一个生产方;事件 lane 不写 `usage_records`、
不扣钱包、不生成账单;控制台总量必须按 `source` 标签分开展示,禁止无标签合并。

| 用量类别 | 生产方 | 通道 | 计费 |
|---|---|---|---|
| LLM 计费行 | muniu | `POST /ingest/usage` | 是(扣钱包) |
| 直连 LLM 用量事件 | 调用方 | `POST /ingest/events`(`kind=LLM`,可选 `model`) | 否 |
| 产品事件 | kongming | `POST /ingest/events`(`kind=PRODUCT`) | 否 |

**S-1 外壳**：`{"version","observed_at","service_id","etag","security_sections","sections"}`；
`X-Jinguan-Signature` 为响应体 RSA-SHA256 PKCS#1 v1.5 裸签名，`X-Jinguan-Key-Id` 为签名 kid；
消费者 MUST 按 kid 从 `GET /.well-known/jwks.json` 取公钥并缓存，未知 kid 强制刷新；
不得固定单公钥，退役/轮换公钥在 JWKS 中并存至旧签名失效。
`If-None-Match` + 304 原样返回同一签名。`sections` 按服务投影：kongming
`tenant_directory/entitlements/policy_packages/market_catalog`，muniu
`tenant_directory/entitlements/policy_packages/pricing/topology/key_revocations`。
`tenant_directory.members.subject` 是 Keycloak sub，MUST 为 UUID；`members.status` 是
租户级成员关系，消费方 MUST NOT 将其当作全局账号停用。目录快照只含 `enabled=true` 条目，
`enabled` 即上架/货架可见，X-01 无 UNLISTED。配额维度由服务解释：kongming 用
`calls_daily/calls_monthly/bot_calls_daily/tool_calls_per_minute`，muniu 用
`rpm/tpm/daily_quota_credits`；未知维度不猜测，缺失维度按未配置处理。

**S-2 命令**：claim 请求体仅 `{"limit":n}`；响应数组元素字段
`id/serviceId/action/actionSchemaVersion/params/reason/actor/status/attempts/maxAttempts/...`；
ack 只接受 `{"status":"SUCCEEDED"|"FAILED","result"?:{}, "error"?:""}`；服务身份绑定目标
`serviceId`，终态重复回执返回 409（消费方按幂等处理）。

**S-4 注册**：`register` 字段 `serviceId/instanceId/environment/version/capabilities/adminCapabilities`，
不含 endpoint/凭据/`startedAt`；`heartbeat` 只含 `serviceId/instanceId`。健康状态走
`POST /ingest/health`（`serviceId/instanceId/status(UP|DEGRADED)/observedAt`），失败不伪造 ready。

- **安全类清单固定**:快照 `security_sections` 由代码固定(kongming 3 项、muniu 4 项,含吊销);
  消费者缺失/非法即 fail-closed。
- **认证**:新控制端点全部要求服务身份(managed=Keycloak client credentials,JWKS 验签,
  `aud` 必须含 `jinguan`; local pre-shared 仅 loopback)；managed 出站 client 必须请求对应 scope：
  `control:register`/`control:snapshot`/`control:command`/`control:usage`，锦官按端点强制校验；
  读者面用 `service:read`。`/ingest/usage` 已由静态 token 切到服务身份(`control:usage`),
  与注册/快照/命令/健康同一套认证;历史匿名管子(价目/吊销)仍按已登记契约执行,
  收口需双方 change 同步,禁止单边改 wire;拓扑管子已收口进统一控制快照,旧匿名端点删除(2026-12-17)。
- **禁止字段**:契约 schema/示例不得含凭据、连接串、服务域配置;注册与用量不接受 endpoint/凭据
  字段(严格字段白名单,未知字段 400)。
- **action 版本**:`reindex`/`cache_purge`/`task_cancel` 与 saga 用
  `tenant_provision`/`tenant_deprovision`/`plan_apply`/`plan_revert`/`catalog_sync` 各自独立
  `x-version`,新增/破坏性调整只升该 action 版本。
- **回滚**:破坏性变更保留上一契约版本(`catalog.json` 哈希 + 服务端兼容窗口),回滚演练见
  `docs/control-ha.md`。
