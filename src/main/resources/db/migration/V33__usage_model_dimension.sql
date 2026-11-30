-- 锦官 V33:用量事件与日聚合增加模型维度;直连 LLM 非计费事件可带 model,
-- 产品事件 model 为空;日聚合唯一键按 model 分桶。迁移只增不改,旧行 model 为空/空串。
ALTER TABLE usage_events ADD COLUMN model VARCHAR(128) NULL;
ALTER TABLE usage_daily_aggregates ADD COLUMN model VARCHAR(128) NOT NULL DEFAULT '';
ALTER TABLE usage_daily_aggregates DROP CONSTRAINT uq_usage_daily;
ALTER TABLE usage_daily_aggregates ADD CONSTRAINT uq_usage_daily
    UNIQUE (source, tenant_key, subject, model, metric, usage_day);