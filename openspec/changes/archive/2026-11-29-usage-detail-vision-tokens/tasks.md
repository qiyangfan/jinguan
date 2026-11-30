# Tasks

## 1. 持久化与对账

- [x] 1.1 Flyway 追加 `vision_tokens BIGINT NOT NULL DEFAULT 0`；确认迁移只增不改、旧行为默认 0。
- [x] 1.2 `UsageRecordEntity` 映射/构造 getter；`billingFactsEqual` 纳入 vision；补“同 ID 不同 vision 冲突”用例。
- [x] 1.3 `UsageRecordRepository.findCandidateRows` 原生查询补 `vision_tokens`；补待结算恢复用例。
- [x] 1.4 迁移前核查：若库内已有 `usage_records`，确认无多模态存量；否则按 design 的兼容策略调整比较。
      2026-11-29 本地 pilot 库（5433）`SELECT count(*) FROM usage_records` = 0；无生产存量，按默认 0 比较。

## 2. API 与展示

- [x] 2.1 `/wallet/usage` 返回 `visionTokens`；重新导出 `openapi.json` 与 web 生成类型。
- [x] 2.2 WalletPage 桌面表格与移动卡片展示视觉 token（沿用 Table/MobileCard，响应式，无裸元素）。
- [x] 2.3 更新 WalletPage 测试夹具与断言；补 375/768/1280 与亮暗走查记录。
      2026-11-29：WalletPage 增视觉 token 用例；Playwright mock 走查 WalletPage/用量观测
      375/768/1280 × 亮/暗共 12 屏，无横向溢出（`overflow:false`，暗态 class 生效），
      截图见 /tmp/jinguan-visual。

## 3. 契约与验收

- [x] 3.1 更新 `ingest-metering` spec（用量明细留存/账单查询）；`contracts/control-plane.md` 标注持久化投影。
- [x] 3.2 `mvn verify` 全绿（含 Testcontainers PG、Checkstyle/PMD/SpotBugs、JaCoCo）；OpenAPI/类型漂移门禁绿。
      2026-11-29：BUILD SUCCESS，207 tests / 0 fail（PG 6/6 未跳过）；隔离端口重导 openapi
      并归一 servers 后与入库逐字节一致。
- [x] 3.3 web `typecheck/lint/format:check/test` 与 WalletPage 测试全绿。
      2026-11-29：typecheck/lint/lint:deps/lint:css/format:check 绿；vitest 58 passed；
      build/size（172.85/180 kB gzip）/e2e 2 passed。
- [x] 3.4 归档后复查 `--specs --strict`，必要时手改主 spec Purpose。
      2026-11-29：已归档为 `2026-11-29-usage-detail-vision-tokens`；Purpose 补“用量观测”；
      `--all --strict` 26/26、`--specs --strict` 25/25。