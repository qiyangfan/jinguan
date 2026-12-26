/* 草稿表单态与 API 契约载荷的相互转换。 */

import type { CapabilityDef, ProviderDef, TopologyPayload } from "@/lib/topology-api";

import type { Draft, ProviderFormState } from "./types";
import { parseNonNegative, parsePositive } from "./validate";

/** 契约载荷 → 表单态草稿：数字字段转为字符串。 */
export function toDraft(payload: TopologyPayload): Draft {
  return {
    providers: payload.providers,
    routes: Object.entries(payload.model_routes).map(([alias, candidates]) => ({
      alias,
      candidates: candidates.map((c) => ({
        provider: c.provider,
        model: c.model,
        priority: String(c.priority),
        weight: String(c.weight),
      })),
    })),
    models: payload.models.map((m: CapabilityDef) => ({
      provider: m.provider,
      model: m.model,
      drop_params: m.drop_params.join(","),
      thinking_lock: m.thinking_lock,
      max_output_tokens: String(m.max_output_tokens),
    })),
  };
}

/** 表单态草稿 → 契约载荷：剔除空白别名路由，非法数字回落为 0。 */
export function toPayload(draft: Draft): TopologyPayload {
  return {
    providers: draft.providers,
    model_routes: Object.fromEntries(
      draft.routes
        .filter((r) => r.alias.trim() !== "")
        .map((r) => [
          r.alias.trim(),
          r.candidates.map((c) => ({
            provider: c.provider,
            model: c.model,
            priority: parseNonNegative(c.priority) ?? 0,
            weight: parseNonNegative(c.weight) ?? 0,
          })),
        ]),
    ),
    models: draft.models.map((m) => ({
      provider: m.provider,
      model: m.model,
      drop_params: m.drop_params
        .split(",")
        .map((s) => s.trim())
        .filter((s) => s !== ""),
      thinking_lock: m.thinking_lock,
      max_output_tokens: parseNonNegative(m.max_output_tokens) ?? 0,
    })),
  };
}

/** 由供应商表单构造契约实体；调用方需已通过 submitBlockedHint 校验。 */
export function providerDefFromForm(form: ProviderFormState): ProviderDef {
  return {
    name: form.name.trim(),
    adapter: form.adapter,
    base_url: form.base_url.trim(),
    keys: form.keys
      .filter((k) => k.env.trim() !== "")
      .map((k) => ({ env: k.env.trim(), weight: parsePositive(k.weight) ?? 1 })),
    weight: parsePositive(form.weight) as number,
    priority: parseNonNegative(form.priority) as number,
  };
}
