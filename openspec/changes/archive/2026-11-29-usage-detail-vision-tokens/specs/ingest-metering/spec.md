## MODIFIED Requirements

### Requirement: 用量明细留存

每一行 SHALL 先于扣账可靠保存到既有用量明细,usage_id 全局唯一,原始计费事实不可改写;
token 维度 SHALL 含 prompt/completion/reasoning/cached/vision,其中 `vision_tokens` 为
prompt 输入中的图像/视频 token 子集,历史行与非视觉请求默认 0。处理投影 SHALL 支持
pending 及既有 accepted/replayed/skipped_unbound/skipped_free/skipped_insufficient;
pending 表示已接收但处理未完成。accepted/replayed SHALL 作为已结算终态,后续失败不得降级。
恢复 SHALL 更新原行投影与尝试统计,不新建重复用量;每次接收或恢复尝试 SHALL 只计一次。

#### Scenario: 每行有解释

- **WHEN** 任意一行用量被处理,无论结果
- **THEN** 明细可解释已结算、待结算、未绑定、免费或失败状态及 token 维度/尝试记录

#### Scenario: 多模态 token 可对账

- **WHEN** 一行多模态用量入账
- **THEN** 明细可按 prompt/completion/reasoning/cached/vision 解释扣款

#### Scenario: 已结算投影不降级

- **GIVEN** 一行投影为 accepted 或 replayed
- **WHEN** 后续重试遭遇余额不足或绑定变化
- **THEN** 结算终态和原归属保持不变

#### Scenario: 扣款成功后修复投影

- **GIVEN** 资金分录已提交,但明细投影尚未更新时进程中断
- **WHEN** 恢复器再次处理
- **THEN** 根据同一幂等分录修复投影,不产生重复扣款

### Requirement: 账单查询

用户必须 (MUST) 能分页查询本人用量明细(新→旧);ADMIN 必须 (MUST) 能按用户查询;
明细与账本流水可互相印证(USAGE 分录 ↔ accepted 明细行,经 refId="usage:{id}" 关联),
token 明细 SHALL 含视觉 token。

#### Scenario: 争议对账
- **WHEN** 用户质疑一笔 USAGE 扣账
- **THEN** 经分录 refId 定位到明细行,核对模型/token(含视觉)/费用