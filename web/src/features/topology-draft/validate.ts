/* 草稿校验规则：与服务端一致的前端预校验，后端校验仍为最终依据。 */

import type { Draft, ProviderEdit } from "./types";

/** 与服务端一致：拓扑数值限制在 ±Integer.MAX_VALUE。 */
export const INT_DOMAIN_MAX = 2_147_483_647;

/** 供应商和 key 权重必须为正整数。 */
export function parsePositive(v: string): number | null {
  const n = Number(v);
  return Number.isInteger(n) && n >= 1 && n <= INT_DOMAIN_MAX ? n : null;
}

/** priority、路由 weight 和 max_output_tokens 使用非负整数；仅 max_output_tokens 的 0 表示不限制。 */
export function parseNonNegative(v: string): number | null {
  const n = Number(v);
  return Number.isInteger(n) && n >= 0 && n <= INT_DOMAIN_MAX ? n : null;
}

/** 整包保存前的预校验；返回首个错误文案，通过时返回空串。 */
export function validateDraft(draft: Draft): string {
  const names = new Set<string>();
  for (const p of draft.providers) {
    if (p.name.trim() === "") return "供应商名称不能为空";
    if (names.has(p.name)) return `供应商 ${p.name} 重复定义`;
    names.add(p.name);
    if (parsePositive(String(p.weight)) === null) return `供应商 ${p.name} 的 weight 必须 ≥ 1`;
    if (p.keys.length === 0) return `供应商 ${p.name} 至少需要一个 env 引用 key`;
    if (p.base_url.trim() === "") return `供应商 ${p.name} 的 base_url 不能为空`;
    for (const k of p.keys) {
      if (k.env.trim() === "") return `供应商 ${p.name} 存在空的 env 引用名`;
    }
  }
  const aliases = new Set<string>();
  for (const r of draft.routes) {
    const alias = r.alias.trim();
    // 判重与生成载荷都使用 trim 后的别名，避免同键覆盖。
    if (alias === "") {
      if (r.candidates.length > 0) return "存在别名为空的路由,请填写别名或删除该路由";
      continue;
    }
    if (aliases.has(alias)) return `路由别名 ${alias} 重复`;
    aliases.add(alias);
    if (r.candidates.length === 0) return `路由别名 ${alias} 的候选列表不能为空`;
    for (const c of r.candidates) {
      if (!names.has(c.provider)) return `路由 ${alias} 引用了未定义的供应商 ${c.provider}`;
      if (c.model.trim() === "") return `路由 ${alias} 存在空模型名`;
      if (parseNonNegative(c.priority) === null || parseNonNegative(c.weight) === null) {
        return `路由 ${alias} 的 priority/weight 必须为非负整数`;
      }
    }
  }
  if (aliases.size === 0) return "model_routes 不能为空:至少需要一个路由别名";
  const caps = new Set<string>();
  for (const m of draft.models) {
    if (!names.has(m.provider)) return `能力目录 ${m.model} 引用了未定义的供应商 ${m.provider}`;
    if (m.model.trim() === "") return "能力目录存在空模型名";
    if (parseNonNegative(m.max_output_tokens) === null) {
      return `能力目录 ${m.model} 的 max_output_tokens 必须为非负整数(0 = 不限制)`;
    }
    // 数据面以 (provider, model) 为主键；重复声明会覆盖配置。
    const cap = `${m.provider}\u0000${m.model.trim()}`;
    if (caps.has(cap)) return `能力目录 ${m.provider}/${m.model} 重复声明`;
    caps.add(cap);
  }
  return "";
}

/** 供应商表单的内联校验提示；通过时返回空串。 */
export function submitBlockedHint(edit: ProviderEdit, draft: Draft | null): string {
  const f = edit.form;
  if (f.name.trim() === "") return "";
  if (draft?.providers.some((p) => p.name === f.name.trim() && p.name !== edit.original)) {
    return `供应商 ${f.name.trim()} 已存在`;
  }
  if (parsePositive(f.weight) === null) return "weight 必须 ≥ 1 的整数";
  if (parseNonNegative(f.priority) === null) return "priority 必须 ≥ 0 的整数";
  if (f.keys.every((k) => k.env.trim() === "")) return "至少填写一个 env 引用名";
  return "";
}
