-- 锦官 V34:补齐调度与查询热点索引。
-- usage_daily_aggregates:聚合查询按日期范围过滤(UsageDailyAggregateRepository.queryFiltered),
--   旧索引只覆盖唯一键前导列,日期范围扫描走全表。
-- control_commands:命令队列调度按 (status, claimed_at) 认领、按 (status IN(...), finished_at)
--   归档(CommandMaintenanceService),仅有 (service_id,status)/(status,updated_at),时间列无索引。
CREATE INDEX idx_usage_daily_day ON usage_daily_aggregates (usage_day);
CREATE INDEX idx_control_commands_status_claimed ON control_commands (status, claimed_at);
CREATE INDEX idx_control_commands_status_finished ON control_commands (status, finished_at);
