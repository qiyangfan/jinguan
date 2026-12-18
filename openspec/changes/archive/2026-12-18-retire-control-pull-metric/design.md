# Design

纯规格对齐,无代码改动。指标、端点、预建序列与负向测试(`LegacyControlIngressResetTest`)已在 merge `d130020`/`ac8b9fd` 落地;本 change 只退役主 spec 中失去对象的需求并修正 README 演进登记,保持权威 spec 与实现一致。

裁决记录:不给快照下发链路新增替代活性指标——快照契约自带版本/ETag/签名校验,消费端 fail-closed,既有 HTTP 状态指标足以暴露链路故障;按「一个事实只由一个序列承载」原则不引入冗余序列。
