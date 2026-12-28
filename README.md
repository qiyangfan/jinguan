# jinguan · 锦官

> 「决敌之资,唯仰锦耳」——蜀锦是蜀汉经济命脉,锦官署即国家经济中枢。
> muniu 平台控制面:用户体系 · 钱包账本 · 支付抽象 · 共享控制数据(PG 权威)。

muniu ADR-0005 裁决的独立控制面产品(另立仓库):muniu 是数据面,锦官是它背后的
用户、钱包与计价中枢。与数据面仅以 HTTP+JSON 契约耦合(协议耦合,非代码耦合)。

目标定位(2026-11-26, ADR-0005):锦官将扩为 longzhong 的 portfolio 共享控制面 + 统一只读服务视图,拥有跨服务共享控制数据(租户/成员/粗角色/套餐/配额/权益/价目/拓扑/共享策略包/目录/钱包/支付/用量);其 web 是锦官控制台。服务域配置(数据源/RAG/工具/工作流/Bot 定义/key 池/供应商凭据等)仍由 kongming/muniu 拥有,锦官只经服务只读 API 展示,不代理写、不直连服务库。SSO/身份归符节/Keycloak,锦官只是 OIDC RP。当前实现仍是 muniu 控制面,重构未落地。

## 架构

Spring Boot + **Spring Modulith**(模块依赖 CI 门禁 + 模块间领域事件)+
六边形(真边界端口)+ DDD 分级建模(核心域深、支撑域简),按业务能力切模块:

| 模块 | 职责 | 要点 |
|---|---|---|
| `user` | 本地授权主体(subject=Keycloak sub)、角色缓存与禁用;不含密码 | 支撑域,建模从简、纪律一致 |
| `wallet` | ★ 钱包账本(核心域) | append-only、refId 幂等、余额非负不变量、per-user 条带锁内含完整事务 |
| `payment` | 支付单状态机 + `PaymentProvider` 出站端口 | mock 渠道演示闭环;订单超时双保险(**懒过期守门保资金正确性 + 游标批量扫描收敛状态**,方案谱系见 [docs/design/payment-timeout.md](docs/design/payment-timeout.md));真实 PSP = 未来一个 adapter |
| `pricing` | 渠道/价目运营与控制快照投影 | 对齐 muniu `admin.PricingView` 逐字段 |
| `topology` | 拓扑三件套运营与控制快照投影 | ETag=内容哈希;官方厂商预设目录(`GET /admin/topology/presets`)供管理页一键回填 |
| `ingest` | 计量接收 → 账本扣账 | 对齐 muniu `UsageRow` PascalCase 负载,服务身份 `control:usage` |
| `security` | JWT + Spring Security(横切) | 无状态;`@AuthenticationPrincipal` 注入 uid |

纪律:全库禁 public setter(工厂+意图方法);词汇统一(`*Service`=应用服务、
`*Repository`=持久化端口);Modulith `verify()` 进 CI——跨模块依赖违规即红。

## 与 muniu 的契约

| 契约 | 方向 | 形态 |
|---|---|---|
| 控制快照 | 锦官 → 已纳管服务拉取 | `GET /control/v1/snapshot`,按服务投影租户、权益、策略、价目、拓扑与吊销名单 |
| 计量 ingest | muniu → 锦官推送 | `POST /ingest/usage` `{"source":"muniu","schema_version":1,"rows":[UsageRow]}`(⚠ Go 无 json tag,PascalCase)+ muniu 服务身份 `control:usage`;source 必须为 muniu |

控制快照和 ingest 均使用服务身份(Keycloak;本地 pre-shared 仅回环),静态 ingest token 已退役。
旧价目/吊销/拓扑匿名拉取入口已退役;木牛旧配置键会启动失败,统一改用 managed 控制快照。

key 吊销投影已实现(2026-09-12):**终态吊销**(`key_revocations` append-only,
ADMIN `POST /admin/keys/{id}/revoke`,不可逆)+ **欠费停服**(`users.suspended_at`,
ingest 余额不足自动置位、任何入账同事务自动清除——充值即恢复)合并为全量快照,
水位经 `sync_watermarks` 与状态变更同事务单调递增,控制快照按最新名单下发;重绑已吊销 key 返回 409。

待结算恢复已实现(2026-10-02,openspec `recover-pending-usage-settlement`):
计量行的接收与结算责任分离——`POST /ingest/usage` 的 2xx 表示该批用量已**可靠落库**
(每行先校验不可变计费事实并预留明细,同 ID 不同事实报 409),不表示全部已扣款。
欠费行留存为已固定归属的待结算事实(`pending`/`skipped_insufficient` 投影),
充值(或管理员入账)提交后由 `UsageSettlementScheduler` 单实例周期恢复自动补扣
(默认 30s 一轮,每轮 ≤100 用户 × 100 行,用户间按最近结算尝试时间公平轮转;
重启、扣账后投影中断、预留后中断均可恢复,资金经 `usage:{ID}` 幂等键最多生效一次),
不依赖数据面重投。首次合法解析的归属固定,key 重绑不转嫁既有用量。

## 演示闭环(一条龙)

```bash
# 浏览器经 Keycloak OIDC 登录,refresh cookie 换 access token
# GET /auth/oidc/start → Keycloak 授权 → /auth/oidc/callback 写 refresh cookie
# 角色来自 Keycloak client jinguan-web 的 client roles(重新登录生效)
curl -s :8090/auth/refresh -b cookies.txt | jq -r .token > token.txt
T=$(cat token.txt); SUBJECT=<Keycloak sub>
# 管理员在 Keycloak 控制台给用户赋 client role jinguan-admin(重新登录生效)
# 然后入账 → mock 支付 → 计量扣账
curl -s :8090/wallet/admin/credit -H "Authorization: Bearer $T" \
  -d "{\"subject\":\"$SUBJECT\",\"amountCredits\":10000000000,\"refId\":\"seed-1\"}"
curl -s :8090/payments/orders -H "Authorization: Bearer $T" \
  -d '{"provider":"mock","amountCredits":2000000000,"currency":"CNY"}'
curl -s :8090/payments/mock/po-xxx/pay          # 模拟收银台支付 → 账本入账
curl -s :8090/wallet/balance -H "Authorization: Bearer $T"   # 余额已变
```

## 运行与测试

```bash
# PG(JINGUAN_DB_URL 默认指向本机 5433;可用任意 PG 实例)
mvn spring-boot:run          # Flyway 自动建表
mvn test                     # 全绿含:演示闭环集成测试 + Modulith 结构门禁
```

容器化(本机 podman 形态):`make docker-build` 构建自包含镜像(web 产物入 jar,
仓库不提交静态构建残留);`make docker-up` 起 PG 17 + 应用(数据落命名卷
jinguan-pgdata,`make docker-down` 保留卷);冒烟:`curl :8090/actuator/health`。

技术栈:Java 25(LTS)· Spring Boot 4.1 · Spring Modulith 2.1(结构门禁进 CI)· JPA ·
Flyway · PostgreSQL(测试 H2 兼容模式,列类型避开 PG 专有;生产 PG 权威);前端
React 19 + Vite 8(Rolldown)+ TypeScript 6 + Tailwind 4 + openapi-fetch(类型化客户端,
契约单源 openapi.json)。

## 可观测

`GET /actuator/prometheus`(与业务同端口;暴露面白名单只含 `health` 与 `prometheus`,`env`/`configprops`
一类可读配置的端点不注册)。指标词汇表、计数点与告警判据见
[docs/design/ops-metrics.md](docs/design/ops-metrics.md):账本写入、计量行归宿、支付状态机。
指标只管趋势与告警,逐笔读数走账本历史与用量明细端点。

## 演进登记

- **全仓评审收口(2026-12-28,`2026-12-28-full-review-remediation` 已归档)**:全仓评审确认的问题全部修复并验证。安全与并发:本地服务身份检查禁用标记、分块请求体大小限制、投影并发旧写与 `service_id` 校验、命令幂等提交独立事务、租户成员/套餐绑定/服务注册唯一键竞争收敛;流程与后台任务:Saga 补偿引用保留与超时重置、告警回退 JSON、租约续租/丢租协作停止与 SMTP 超时、用量事件按主键分批清理、命令清理批量查询引用、审计 CSV 公式注入与 `SELECT *` 清理、写事务回滚规则;前端:登录故障与未配置区分、JWT 中文用户名 UTF-8、移动端入口与 44px 触控高度、错误/空/加载状态、时间格式、拓扑删除确认、移动卡片布局与暗色主题变量补齐。后端 `mvn verify` 249 项测试全绿,前端 CI 门禁与浏览器测试全绿;不新增迁移、不改变对外契约。
- 身份安全(2026-11-20,`unified-identity-oidc` 已归档):HS256→RS256 非对称签名 + JWKS 公钥发布;refresh 落库轮换、重用检测与 30 秒并发宽限;账号禁用(disabled)与欠费停服语义分离;首注册 ADMIN 以护栏行锁原子化。**签名密钥持久化**:挂载目录 `active.pem`(PKCS#8 私钥)+ `retired/*.pem`(退役公钥),kid 取公钥指纹(RFC 7638,跨重启稳定);轮换 = 旧 `active.pem` 移入 `retired/` 并重启,退役公钥至少保留至其签发 refresh 过期(默认 7 天)后移除,JWKS 全程同时发布新旧公钥;未挂载时退化为进程内临时密钥(启动告警,仅限开发)。IdP 由平台 Keycloak 提供。
- **单一身份(2026-11-21)**:锦官删除本地注册/登录/改密与 `users` 密码列;主键改为Keycloak `sub`(`principals.subject`),账本/订单/API key/refresh/用量外键全部按 subject。新增 OIDC RP(`/auth/oidc/start|callback|enabled`,PKCE S256 + state 单次 + JWKS 验签)与 `/auth/logout/sso`;首登仅建无权限 USER 资料。break-glass 默认关闭,凭据只走环境变量、短时 ADMIN、逐次审计。旧 access/refresh 在 TTL 后自然失效;回滚依赖旧库快照。
- Event Publication Registry(事件持久化+重放):当前支付入账为同事务强一致;
  规模化后切换持久化事件实现最终一致。
- 收款维持 Mock(2026-10-02 owner 终态裁决,无限期):真实 PSP 不排期、不评审;`PaymentProvider` 出站端口契约保留,重启条件 = owner 明确立项(出现真实收款需求),此前任何会话不得将其列为待办或开放项。本轮待结算恢复与 Key ID 绑定亦按此边界不接真实渠道。
- key 代签(自校验 key 联动 ADR-0006):待立项。
- 采集面暴露(2026-12-18 收口改版):旧数据面拉取端点(价目/吊销/拓扑)已全量退役,`/control/v1/*` 一律服务身份认证,
  原「muniu 拉取认证头」演进项随之销项;`/actuator/prometheus` 维持匿名可读 + 部署网络隔离(compose 绑定
  `127.0.0.1:8090`)。**裁决:当前单主机回环形态下不构成现实风险,本条不排期、不反复评审**;硬触发条件 =
  多主机/跨网段部署立项时,先落地采集面入口隔离或认证。
- 集群化:per-user JVM 条带锁 → 账本行锁/分布式锁。
- 工具链跟进（2026-10-18 upgrade-tech-stack 后存量）：PG 18（待 Boot 管理 Flyway 对 18 的支持矩阵核验）、
  TypeScript 7（待 7.1 稳定编程 API + typescript-eslint 完整适配，当前 6.0.3 桥接）、Node 26（2027 观察）、
  Java 27（下一 LTS 周期）、openapi-typescript 对 TS 6 的 peer 声明（产物已实证无碍）。
- 依赖大版本观望（2026-12-26 登记_minor/patch 已全量跟进，以下为有意不升的大版本）：TypeScript 7（上表）、
  stylelint 18 / @testing-library/jest-dom 8（发布很新，等 patch 沉淀）、testcontainers-java 2.0.5
  （x.0.0 系不稳定大版本，1.21.4 稳定）、json-schema-validator 3.0.9（x.0.0 系同上，1.5.6 稳定）。
- 调度器线程池:两个 `@Scheduled` 任务(订单过期收敛 + 待结算恢复)共享 Spring Boot 默认单线程调度器,
  串行执行。积压场景下一轮恢复可长时间占住调度线程,拖慢过期扫描的及时性(资金正确性不受影响——
  过期有回调懒守门兜底)。两者出现互相拖延时,设 `spring.task.scheduling.pool.size: 2` 即解除。
- 前端:深浅主题已就位(token 单源+防 FOUC+切换持久化);响应式(窄屏顶部导航/表格横滚/表单换行)已就位;国际化(i18n 文案抽取)随门户多语言需求排期——控制面当前单语中文,与 kongming 前端现状一致。
