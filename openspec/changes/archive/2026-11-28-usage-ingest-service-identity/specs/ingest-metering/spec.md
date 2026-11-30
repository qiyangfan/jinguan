## MODIFIED Requirements

### Requirement: ingest 行契约

`POST /ingest/usage` 必须接受 `{"source":"muniu","schema_version":1,"rows":[UsageRow]}`
负载；认证必须 (MUST) 经 muniu 的服务身份 Bearer（managed=Keycloak client credentials，
scope `control:usage`；local pre-shared 仅回环），`source` 必须 (MUST) 为 muniu，
`schema_version` 必须 (MUST) 为 1；行字段名逐字段对齐 muniu UsageRow（PascalCase record，
禁止改 camelCase），未知信封/行字段必须 (MUST) 400。

#### Scenario: 错误 token 拒绝
- **WHEN** Bearer token 无效、缺失或缺少 `control:usage` scope
- **THEN** 401/403，整批不处理

#### Scenario: 来源不一致拒绝
- **WHEN** 认证服务不是 muniu，或信封 `source` 不是 muniu
- **THEN** 403，整批不处理，不落库

#### Scenario: 未知字段拒绝
- **WHEN** 信封或行携带契约外字段
- **THEN** 400，整批不处理
