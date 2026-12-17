# Spec Delta

## ADDED Requirements

### Requirement: 告警通道按优先级兜底投递

Webhook 与邮件同时启用时，告警 MUST 先投递 Webhook；Webhook 失败后 MUST 尝试邮件。任一通道成功即视为该事件已投递；一轮中所有启用通道均失败时，事件重试次数 MUST 只增加一次。

#### Scenario: Webhook 成功时不发送兜底邮件

- **GIVEN** Webhook 与邮件均已启用
- **WHEN** Webhook 接收告警成功
- **THEN** 事件标记为已投递，邮件不重复发送该事件

#### Scenario: Webhook 失败后邮件成功

- **GIVEN** Webhook 与邮件均已启用
- **WHEN** Webhook 失败且邮件投递成功
- **THEN** 事件标记为已投递，不在后续轮次重发 Webhook

#### Scenario: 所有启用通道均失败

- **GIVEN** Webhook 与邮件均已启用
- **WHEN** 本轮 Webhook 与邮件投递都失败
- **THEN** 事件保持待投递或按既有上限进入失败态，且本轮只增加一次事件重试次数
