# 当前 schema 快照(生成式)

> 本文件的「表与列/触发器」区段由 `SchemaSnapshotDocTest`(testcontainers 真库)从
> `information_schema` 生成,是「当前 schema 最终形态」的唯一权威视图——三十余笔迁移
> 只增不改的历史演进不在本文呈现,追溯单笔变更请看 `src/main/resources/db/migration/`
> 各 V 文件与 `scripts/migration-guard-baseline.txt`。
>
> CI 门禁:schema 变化而本文未同步更新时,`scripts/check-schema-snapshot.sh` 即红。

重建方式(需要 Docker,testcontainers 起真库跑满 Flyway 后生成):

```bash
JINGUAN_SCHEMA_SNAPSHOT_LOCAL=1 bash scripts/check-schema-snapshot.sh
```

## 判读须知

- `ledger_entries` 为 append-only:数据库触发器(`V9__Ledger_append_only`)拦截 UPDATE/DELETE。
- V1 注释中的 `amount_micros` 已被 `V6__credit_base.sql` 改名为 `amount_credits`,以本快照为准。
- 迁移不可变:任何已合入的 V 文件禁止修改,新增结构一律新增 V 文件。

<!-- EXPORTED-SCHEMA-BEGIN:以下内容由 SchemaSnapshotDocTest 生成,手工编辑会被 CI 漂移门禁拒绝 -->

```
alert_events:
  id character varying NOT NULL
  severity character varying NOT NULL
  source character varying NOT NULL
  type character varying NOT NULL
  tenant_key character varying
  service_id character varying
  dedup_key character varying NOT NULL
  observed_at timestamp without time zone NOT NULL
  payload_json text NOT NULL
  runbook character varying
  status character varying NOT NULL
  attempts integer NOT NULL
  last_error character varying
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
  delivered_at timestamp without time zone
  acked_at timestamp without time zone
  acked_by character varying
api_key_bindings:
  key_id character varying NOT NULL
  bound_at timestamp without time zone NOT NULL
  subject character varying NOT NULL
break_glass_audit:
  id bigint NOT NULL
  subject character varying NOT NULL
  source_ip character varying NOT NULL
  issued_at timestamp without time zone NOT NULL
  expires_at timestamp without time zone NOT NULL
catalog_entries:
  id character varying NOT NULL
  entry_key character varying NOT NULL
  bot_key character varying NOT NULL
  bot_tenant_key character varying
  title character varying NOT NULL
  summary character varying
  visibility character varying NOT NULL
  tenant_id character varying
  entitlement_key character varying
  enabled boolean NOT NULL
  featured boolean NOT NULL
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
control_audit_archive:
  id character varying NOT NULL
  occurred_at timestamp without time zone NOT NULL
  actor character varying NOT NULL
  actor_kind character varying NOT NULL
  actor_role character varying
  action character varying NOT NULL
  target_type character varying
  target_id character varying
  tenant_key character varying
  reason character varying
  summary_json text
  result character varying NOT NULL
  request_id character varying
  archived_at timestamp without time zone NOT NULL
control_audit_log:
  id character varying NOT NULL
  occurred_at timestamp without time zone NOT NULL
  actor character varying NOT NULL
  actor_kind character varying NOT NULL
  actor_role character varying
  action character varying NOT NULL
  target_type character varying
  target_id character varying
  tenant_key character varying
  reason character varying
  summary_json text
  result character varying NOT NULL
  request_id character varying
control_commands:
  id character varying NOT NULL
  service_id character varying NOT NULL
  action character varying NOT NULL
  action_schema_version integer NOT NULL
  params_json text NOT NULL
  reason character varying NOT NULL
  actor character varying NOT NULL
  idempotency_key character varying NOT NULL
  status character varying NOT NULL
  attempts integer NOT NULL
  max_attempts integer NOT NULL
  claimed_by character varying
  claimed_at timestamp without time zone
  result_json text
  error character varying
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
  finished_at timestamp without time zone
control_sagas:
  id character varying NOT NULL
  saga_type character varying NOT NULL
  idempotency_key character varying NOT NULL
  status character varying NOT NULL
  context_json text NOT NULL
  reason character varying
  actor character varying
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
  closed_at timestamp without time zone
  close_reason character varying
control_versions:
  id character varying NOT NULL
  version bigint NOT NULL
  observed_at timestamp without time zone
key_revocations:
  id bigint NOT NULL
  key_id character varying NOT NULL
  reason character varying NOT NULL
  created_at timestamp without time zone NOT NULL
  operator_subject character varying
ledger_entries:
  id bigint NOT NULL
  amount_credits bigint NOT NULL
  reason character varying NOT NULL
  ref_id character varying NOT NULL
  note character varying
  created_at timestamp without time zone NOT NULL
  subject character varying NOT NULL
  operator_subject character varying
mock_payment_orders:
  order_id character varying NOT NULL
  amount_credits bigint NOT NULL
  currency character varying NOT NULL
  status character varying NOT NULL
  created_at timestamp without time zone NOT NULL
  paid_at timestamp without time zone
  expires_at timestamp without time zone
  subject character varying NOT NULL
oidc_login_states:
  state_hash character varying NOT NULL
  nonce character varying NOT NULL
  code_verifier character varying NOT NULL
  return_to character varying
  expires_at timestamp without time zone NOT NULL
  consumed_at timestamp without time zone
plan_entitlements:
  id character varying NOT NULL
  plan_id character varying NOT NULL
  entitlement_key character varying NOT NULL
plan_quotas:
  id character varying NOT NULL
  plan_id character varying NOT NULL
  dimension character varying NOT NULL
  unit character varying NOT NULL
  limit_value bigint NOT NULL
plans:
  id character varying NOT NULL
  plan_key character varying NOT NULL
  name character varying NOT NULL
  status character varying NOT NULL
  version integer NOT NULL
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
policy_packages:
  id character varying NOT NULL
  package_key character varying NOT NULL
  service_id character varying NOT NULL
  scope character varying NOT NULL
  tenant_id character varying
  active_ruleset_version character varying
  previous_ruleset_version character varying
  active_version integer NOT NULL
  status character varying NOT NULL
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
pricing_entries:
  alias character varying NOT NULL
  currency character varying NOT NULL
  input_credits bigint NOT NULL
  cached_input_credits bigint NOT NULL
  output_credits bigint NOT NULL
  timezone character varying
  time_windows_json text
  updated_at timestamp without time zone NOT NULL
principals:
  subject character varying NOT NULL
  username character varying NOT NULL
  role character varying NOT NULL
  disabled boolean NOT NULL
  suspended_at timestamp without time zone
  created_at timestamp without time zone NOT NULL
refresh_sessions:
  jti character varying NOT NULL
  expires_at timestamp without time zone NOT NULL
  consumed boolean NOT NULL
  rotated_at timestamp without time zone
  replaced_jti character varying
  subject character varying NOT NULL
saga_steps:
  id character varying NOT NULL
  saga_id character varying NOT NULL
  seq integer NOT NULL
  name character varying NOT NULL
  kind character varying NOT NULL
  action character varying
  action_schema_version integer
  params_json text
  command_id character varying
  status character varying NOT NULL
  attempts integer NOT NULL
  error character varying
  started_at timestamp without time zone
  finished_at timestamp without time zone
  service_id character varying
  compensation_action character varying
  compensation_schema_version integer
  compensation_params_json text
scheduler_leases:
  name character varying NOT NULL
  owner character varying NOT NULL
  expires_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
service_instances:
  id character varying NOT NULL
  service_id character varying NOT NULL
  instance_id character varying NOT NULL
  environment character varying NOT NULL
  version character varying NOT NULL
  capabilities_json text NOT NULL
  admin_capabilities_json text NOT NULL
  registered_at timestamp without time zone NOT NULL
  last_seen_at timestamp without time zone NOT NULL
service_projections:
  service_id character varying NOT NULL
  etag character varying
  version character varying
  observed_at timestamp without time zone
  fetched_at timestamp without time zone NOT NULL
  payload_json text NOT NULL
sync_watermarks:
  name character varying NOT NULL
  version bigint NOT NULL
tenant_members:
  id character varying NOT NULL
  tenant_id character varying NOT NULL
  subject character varying NOT NULL
  role character varying NOT NULL
  status character varying NOT NULL
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
tenant_plan_bindings:
  id character varying NOT NULL
  tenant_id character varying NOT NULL
  plan_id character varying NOT NULL
  status character varying NOT NULL
  bound_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
tenants:
  id character varying NOT NULL
  tenant_key character varying NOT NULL
  name character varying NOT NULL
  status character varying NOT NULL
  created_at timestamp without time zone NOT NULL
  updated_at timestamp without time zone NOT NULL
topology_models:
  provider character varying NOT NULL
  model character varying NOT NULL
  drop_params_json text
  thinking_lock boolean NOT NULL
  max_output_tokens bigint NOT NULL
  updated_at timestamp without time zone NOT NULL
topology_providers:
  name character varying NOT NULL
  adapter character varying NOT NULL
  base_url character varying NOT NULL
  keys_json text NOT NULL
  weight bigint NOT NULL
  priority bigint NOT NULL
  updated_at timestamp without time zone NOT NULL
topology_routes:
  alias character varying NOT NULL
  candidates_json text NOT NULL
  updated_at timestamp without time zone NOT NULL
usage_daily_aggregates:
  id character varying NOT NULL
  source character varying NOT NULL
  tenant_key character varying NOT NULL
  subject character varying NOT NULL
  metric character varying NOT NULL
  usage_day date NOT NULL
  quantity bigint NOT NULL
  updated_at timestamp without time zone NOT NULL
  model character varying NOT NULL
usage_events:
  id character varying NOT NULL
  source character varying NOT NULL
  event_id character varying NOT NULL
  tenant_key character varying
  subject character varying
  entitlement_key character varying
  metric character varying NOT NULL
  quantity bigint NOT NULL
  unit character varying NOT NULL
  kind character varying NOT NULL
  occurred_at timestamp without time zone NOT NULL
  received_at timestamp without time zone NOT NULL
  aggregated_at timestamp without time zone
  model character varying
usage_records:
  id bigint NOT NULL
  usage_id character varying NOT NULL
  key_id character varying NOT NULL
  tenant_id character varying
  model_alias character varying
  upstream_model character varying
  status character varying
  error_class character varying
  prompt_tokens bigint NOT NULL
  completion_tokens bigint NOT NULL
  reasoning_tokens bigint NOT NULL
  cached_tokens bigint NOT NULL
  cost_credits bigint NOT NULL
  currency character varying
  source_created_at character varying
  final_outcome character varying NOT NULL
  attempts integer NOT NULL
  last_attempt_at timestamp without time zone NOT NULL
  last_settlement_attempt_at timestamp without time zone
  subject character varying
  vision_tokens bigint NOT NULL

```

触发器:

```
control_audit_log · control_audit_log_no_update · BEFORE
ledger_entries · ledger_entries_append_only · BEFORE
```

<!-- EXPORTED-SCHEMA-END -->
