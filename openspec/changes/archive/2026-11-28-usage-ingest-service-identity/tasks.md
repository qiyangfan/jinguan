# Tasks

## 1. 锦官接收端

- [x] 1.1 `/ingest/usage` 切服务身份（`control:usage`）+ 严格信封（source/schema_version/rows）。
- [x] 1.2 删除 `jinguan.ingest.token` 配置、docker-compose 环境与文档引用。
- [x] 1.3 测试：muniu 200 / 匿名 401 / 越权 403 / 来源不一致 403 / 版本与未知字段 400；既有用量/指标测试切新信封。
- [x] 1.4 更新 `contracts/control-plane.md`、README、服务身份 runbook、`openspec/config.yaml`。

## 2. muniu 上报端

- [x] 2.1 `UsageSink` 复用 `control.Client`（统一 Bearer + `X-Service-Id`），删除 `metering.IngestSink` 重复路径。
- [x] 2.2 端到端夹具断言服务身份头与 `source/schema_version/rows` 信封；迁移传输边界用例。

## 3. 验收

- [x] 3.1 `mvn test` 相关集成/契约用例全绿；`openspec validate --all --strict` 通过。
- [x] 3.2 muniu `make check` 全绿（含 wire 契约、race、web）。
- [x] 3.3 归档本 change 后复查 `--specs --strict`，同步两仓 HANDOFF。
