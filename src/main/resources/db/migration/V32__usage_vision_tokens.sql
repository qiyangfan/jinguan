-- 锦官 V32:用量明细补齐视觉 token(多模态输入子集);迁移只增不改,历史行默认 0。
ALTER TABLE usage_records ADD COLUMN vision_tokens BIGINT NOT NULL DEFAULT 0;