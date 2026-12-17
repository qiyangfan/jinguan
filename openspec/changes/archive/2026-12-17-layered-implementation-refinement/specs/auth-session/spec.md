# Spec Delta

## ADDED Requirements

### Requirement: 浏览器会话续期单飞

同一浏览器运行时内，由启动恢复、受保护 API 重放或文件下载触发的并发续期 MUST 共用一个 refresh 请求，并将同一续期结果提供给所有等待者。

#### Scenario: API 与下载同时触发续期

- **GIVEN** 受保护 API 与文件下载同时收到 401
- **WHEN** 两者都尝试续期会话
- **THEN** 浏览器只发送一次 `/auth/refresh`，并使用同一新 access token 分别重试原请求

#### Scenario: 多个入口共用续期失败

- **GIVEN** 多个入口正在等待同一 refresh 请求
- **WHEN** refresh 请求失败
- **THEN** 所有等待者收到失败结果，原受保护请求不进入无限重试
