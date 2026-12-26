/* 拓扑草稿的操作集合：纯函数，输入旧草稿返回新草稿，供页面编排层调用。 */

import type { ProviderDef } from "@/lib/topology-api";

import { providerDefFromForm } from "./convert";
import type { Draft, ModelRow, ProviderEdit } from "./types";

/** 新路由候选与「添加候选」按钮的统一初值。 */
function emptyCandidate(provider: string) {
  return { provider, model: "", priority: "0", weight: "0" };
}

/** 新能力目录行的统一初值。 */
function emptyModelRow(provider: string): ModelRow {
  return {
    provider,
    model: "",
    drop_params: "",
    thinking_lock: false,
    max_output_tokens: "0",
  };
}

/** 生成本次会话内未占用的路由别名；页面保存后整包下发，序号只需会话内唯一。 */
export function nextRouteAlias(routes: { alias: string }[]): string {
  let n = 1;
  while (routes.some((r) => r.alias === `new-alias-${n}`)) {
    n += 1;
  }
  return `new-alias-${n}`;
}

/** 新增一条路由，候选默认指向第一个供应商。 */
export function addRoute(draft: Draft): Draft {
  return {
    ...draft,
    routes: [
      ...draft.routes,
      {
        alias: nextRouteAlias(draft.routes),
        candidates: [emptyCandidate(draft.providers[0]?.name ?? "")],
      },
    ],
  };
}

/** 在指定路由末尾追加一个候选。 */
export function addCandidate(draft: Draft, routeIndex: number): Draft {
  return {
    ...draft,
    routes: draft.routes.map((r, i) =>
      i === routeIndex
        ? { ...r, candidates: [...r.candidates, emptyCandidate(draft.providers[0]?.name ?? "")] }
        : r,
    ),
  };
}

/** 删除指定路由的一个候选。 */
export function removeCandidate(draft: Draft, routeIndex: number, candidateIndex: number): Draft {
  return {
    ...draft,
    routes: draft.routes.map((r, i) =>
      i === routeIndex
        ? { ...r, candidates: r.candidates.filter((_, j) => j !== candidateIndex) }
        : r,
    ),
  };
}

/** 更新指定路由的一个候选字段。 */
export function updateCandidate<K extends "provider" | "model" | "priority" | "weight">(
  draft: Draft,
  routeIndex: number,
  candidateIndex: number,
  field: K,
  value: CandidateRowValue[K],
): Draft {
  return {
    ...draft,
    routes: draft.routes.map((r, i) =>
      i === routeIndex
        ? {
            ...r,
            candidates: r.candidates.map((x, j) =>
              j === candidateIndex ? { ...x, [field]: value } : x,
            ),
          }
        : r,
    ),
  };
}

type CandidateRowValue = {
  provider: string;
  model: string;
  priority: string;
  weight: string;
};

/** 更新指定路由的别名。 */
export function updateRouteAlias(draft: Draft, routeIndex: number, alias: string): Draft {
  return {
    ...draft,
    routes: draft.routes.map((r, i) => (i === routeIndex ? { ...r, alias } : r)),
  };
}

/** 删除指定路由。 */
export function removeRoute(draft: Draft, routeIndex: number): Draft {
  return { ...draft, routes: draft.routes.filter((_, i) => i !== routeIndex) };
}

/** 按别名删除路由（删除确认框入口；别名重复时整组删除）。 */
export function removeRouteByAlias(draft: Draft, alias: string): Draft {
  return { ...draft, routes: draft.routes.filter((r) => r.alias !== alias) };
}

/** 新增一条能力目录行，默认指向第一个供应商。 */
export function addModel(draft: Draft): Draft {
  return { ...draft, models: [...draft.models, emptyModelRow(draft.providers[0]?.name ?? "")] };
}

/** 更新指定能力目录行的一个字段。 */
export function updateModel<K extends keyof ModelRowValue>(
  draft: Draft,
  modelIndex: number,
  field: K,
  value: ModelRowValue[K],
): Draft {
  return {
    ...draft,
    models: draft.models.map((x, i) => (i === modelIndex ? { ...x, [field]: value } : x)),
  };
}

type ModelRowValue = {
  provider: string;
  model: string;
  drop_params: string;
  thinking_lock: boolean;
  max_output_tokens: string;
};

/** 删除指定能力目录行。 */
export function removeModel(draft: Draft, modelIndex: number): Draft {
  return { ...draft, models: draft.models.filter((_, i) => i !== modelIndex) };
}

/**
 * 按供应商表单落地草稿：新增或按原名替换；改名时联动回填能力目录与路由候选的
 * 供应商引用，并把预设建议模型去重写入能力目录。
 */
export function applyProviderEdit(draft: Draft, edit: ProviderEdit): Draft {
  const def = providerDefFromForm(edit.form);
  const providers =
    edit.original === null
      ? [...draft.providers, def]
      : draft.providers.map((p) => (p.name === edit.original ? def : p));
  const renamed = edit.original !== null && edit.original !== def.name;
  const models = draft.models.map((m) =>
    renamed && m.provider === edit.original ? { ...m, provider: def.name } : m,
  );
  const routes = draft.routes.map((r) => ({
    ...r,
    candidates: r.candidates.map((c) =>
      renamed && c.provider === edit.original ? { ...c, provider: def.name } : c,
    ),
  }));
  // 用最终模型名判重，避免改名后回填出重复的 (provider, model)。
  const existing = new Set(models.map((m) => `${m.provider}\u0000${m.model}`));
  for (const model of edit.presetModels) {
    const key = `${def.name}\u0000${model}`;
    if (!existing.has(key)) {
      models.push({
        provider: def.name,
        model,
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "0",
      });
      existing.add(key);
    }
  }
  return { ...draft, providers, models, routes };
}

/** 删除指定供应商。 */
export function removeProvider(draft: Draft, name: string): Draft {
  return { ...draft, providers: draft.providers.filter((p) => p.name !== name) };
}

/** 供应商仍被路由或能力目录引用时返回提示文案，可删除时返回空串。 */
export function providerDeleteBlockedHint(draft: Draft, name: string): string {
  const used =
    draft.routes.some((r) => r.candidates.some((c) => c.provider === name)) ||
    draft.models.some((m) => m.provider === name);
  return used ? `供应商 ${name} 仍被模型路由或能力目录引用,请先清理对应引用再删除` : "";
}

/** 由既有供应商回填编辑表单。 */
export function providerEditFromDef(p: ProviderDef): ProviderEdit {
  return {
    original: p.name,
    form: {
      name: p.name,
      adapter: p.adapter,
      base_url: p.base_url,
      weight: String(p.weight),
      priority: String(p.priority),
      keys: p.keys.map((k) => ({ env: k.env, weight: String(k.weight) })),
    },
    presetModels: [],
    presetVariants: [],
  };
}
