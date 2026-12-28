-- Saga 服务步骤持久化服务归属与补偿描述;旧步骤保留 NULL 供兼容读取。
ALTER TABLE saga_steps ADD COLUMN service_id VARCHAR(64) NULL;
ALTER TABLE saga_steps ADD COLUMN compensation_action VARCHAR(64) NULL;
ALTER TABLE saga_steps ADD COLUMN compensation_schema_version INT NULL;
ALTER TABLE saga_steps ADD COLUMN compensation_params_json TEXT NULL;
