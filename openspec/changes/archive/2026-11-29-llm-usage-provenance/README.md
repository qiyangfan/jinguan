# llm-usage-provenance

把 LLM“计费”和“观测”拆开：`/ingest/usage` 计费行仍只认 muniu；
`/ingest/events` 接受已认证生产方的 `kind=LLM` 非计费事件并增加 model 维度。
直连部署（kongming ADR-007）的 LLM 用量因此可见，但不产生第二套计费。

跨仓：kongming `openspec/changes/llm-usage-provenance`（生产方，默认关闭）、
muniu `openspec/changes/llm-usage-provenance`（计费来源口径同步）。本仓提供接收面，
先上接收面、生产方后开，零双计。