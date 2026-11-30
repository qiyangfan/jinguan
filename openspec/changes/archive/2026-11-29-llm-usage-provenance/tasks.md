# Tasks

## 0. 实施前闸门

- [x] 0.1 确认直连 LLM 用量在锦官侧**只做非计费观测**；若要求扣钱包/开票，另立多生产者定价 change，本 change 暂停。
      2026-11-29 复核：proposal/design/spec delta 均为非计费观测，扣钱包仍只走 `/ingest/usage`。
- [x] 0.2 与 kongming/muniu 同名 change 对齐：接收面先上、生产方后开；默认关闭，零双计。
      kongming/muniu 同名 change 已在各自仓立项（生产方默认关闭）；本仓接收面先上，兼容旧生产者。

## 1. 接收面与聚合

- [x] 1.1 迁移：`usage_events` 增 `model VARCHAR(128) NULL`；`usage_daily_aggregates` 增 `model VARCHAR(128) NOT NULL DEFAULT ''`，唯一键改为 `(source,tenant_key,subject,model,metric,usage_day)`。
- [x] 1.2 `UsageEventController/EventInput/Normalized/UsageEventEntity` 增 `model`；`UsageEventValidation` 去掉“LLM 只认 muniu”与 `rejectKongmingLlmMetric`，保留 metric/kind/时间/长度校验；模型可选、trim、≤128。
- [x] 1.3 `UsageEventService` 聚合键/持久化/`AggregateView` 增 model；`/admin/usage-aggregates` 增可选 model 过滤；产品事件 model 为空。
- [x] 1.4 `usage-events.schema.json` 增可选 model；重算 `catalog.json` 哈希；更新示例与 `ControlContractHarnessTest`；重新导出 `openapi.json` 与 web 类型。
- [x] 1.5 测试：kongming 直连 `kind=LLM` 200（原 400 用例反转）；model 分桶/过滤；产品事件零回归；计费隔离（不写 `usage_records`/不扣钱包）；401/403；未来时间/超长 model 负向。
- [x] 1.6 控制台用量页：按 source/tenant/model 展示非计费 LLM 用量（与 WalletPage 计费明细分栏/分页），标准件实现，响应式；不合并为无 source 标签的总额。

## 2. 契约与共享文档

- [x] 2.1 `ingest-metering` spec：跨产品用量接收改为“计费行只 muniu；直连 LLM 非计费事件可观测”；新增模型维度要求。
- [x] 2.2 `contracts/control-plane.md` 用量表：LLM 计费行 → muniu；直连 LLM 事件（非计费）→ 调用方；产品事件 → kongming。
- [x] 2.3 聚合层 `CONTROL-PLANE-BOUNDARY.md`/`CONTROL-PLANE-PROJECT.md` §5.3/§8 CP-02：把“LLM 只由 muniu”改为“LLM 计费行只 muniu；每个调用一个生产方；总量按 source 展示”。
- [x] 2.4 与 kongming/muniu 同名 change 互引；三仓归档前复查 `--specs --strict`。
      2026-11-29：本仓 README 已互引；jinguan `--all --strict` 28/28、`--specs --strict` 25/25。

## 3. 验收

- [x] 3.1 `mvn verify` 全绿（含 Testcontainers PG、Checkstyle/PMD/SpotBugs、JaCoCo）；OpenAPI/类型漂移门禁绿。
      2026-11-29：BUILD SUCCESS，207 tests / 0 fail（PG 6/6 未跳过）；隔离端口重导 openapi 后
      servers 归一，与入库 openapi.json 逐字节一致；web 生成类型无漂移。
- [x] 3.2 真实 Keycloak 服务身份：kongming/muniu token 分别上报，验证 source/权限/幂等；直连事件不产生钱包流水。
      2026-11-29 managed 冒烟（隔离 19090，真实 realm longzhong）：muniu `/ingest/usage`
      200（VisionTokens=3 落库）；kongming 身份 403；source 不一致 403；同 token 改请求
      `control:register`（有 aud、无 usage scope）403；kongming `kind=LLM`+model 200、重投
      replayed=1；产品事件 200；匿名 401。事件不写 usage_records、ledger_entries 保持 0。
      修复：managed token 缺端点 scope 原返回 401，与 runbook/local 语义不符，改为 403。
- [x] 3.3 契约 harness 三仓必跑；失败报告含字段/方向/版本。
      2026-11-29：jinguan `ControlContractHarnessTest/ControlContractTypesTest` 绿
      （catalog 哈希、示例、DTO 字段覆盖）；muniu `go test ./internal/control/...` ok；
      kongming `pytest -q tests/test_control.py` 39 passed。无失败报告。