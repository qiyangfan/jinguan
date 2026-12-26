/* 拓扑草稿状态机：useReducer 承载草稿与「未保存」标记，页面组件只做编排。 */

import type { TopologyPayload } from "@/lib/topology-api";

import { toDraft } from "./convert";
import {
  addCandidate,
  addModel,
  addRoute,
  applyProviderEdit,
  removeCandidate,
  removeModel,
  removeProvider,
  removeRoute,
  removeRouteByAlias,
  updateCandidate,
  updateModel,
  updateRouteAlias,
} from "./operations";
import type { Draft, ProviderEdit } from "./types";

/** 草稿状态机的全部动作。 */
export type DraftAction =
  | { type: "hydrate"; payload: TopologyPayload }
  | { type: "addRoute" }
  | { type: "updateRouteAlias"; routeIndex: number; alias: string }
  | { type: "removeRoute"; routeIndex: number }
  | { type: "removeRouteByAlias"; alias: string }
  | {
      type: "updateCandidate";
      routeIndex: number;
      candidateIndex: number;
      field: "provider" | "model" | "priority" | "weight";
      value: string;
    }
  | { type: "addCandidate"; routeIndex: number }
  | { type: "removeCandidate"; routeIndex: number; candidateIndex: number }
  | { type: "addModel" }
  | {
      type: "updateModel";
      modelIndex: number;
      field: "provider" | "model" | "drop_params" | "thinking_lock" | "max_output_tokens";
      value: string | boolean;
    }
  | { type: "removeModel"; modelIndex: number }
  | { type: "applyProviderEdit"; edit: ProviderEdit }
  | { type: "removeProvider"; name: string }
  /** 保存成功且保存期间无并发编辑时清除「未保存」标记。 */
  | { type: "markClean" };

/** 「存在未保存修改」标记；所有草稿动作共用。 */
function markDirty(state: DraftState, fn: (draft: Draft) => Draft): DraftState {
  return { ...state, dirty: true, draft: state.draft === null ? null : fn(state.draft) };
}

/** 每个动作都会把草稿标记为「存在未保存修改」。 */
export function draftReducer(state: DraftState, action: DraftAction): DraftState {
  switch (action.type) {
    case "hydrate":
      return { ...state, draft: toDraft(action.payload) };
    case "addRoute":
      return markDirty(state, addRoute);
    case "updateRouteAlias":
      return markDirty(state, (d) => updateRouteAlias(d, action.routeIndex, action.alias));
    case "removeRoute":
      return markDirty(state, (d) => removeRoute(d, action.routeIndex));
    case "removeRouteByAlias":
      return markDirty(state, (d) => removeRouteByAlias(d, action.alias));
    case "updateCandidate":
      return markDirty(state, (d) =>
        updateCandidate(d, action.routeIndex, action.candidateIndex, action.field, action.value),
      );
    case "addCandidate":
      return markDirty(state, (d) => addCandidate(d, action.routeIndex));
    case "removeCandidate":
      return markDirty(state, (d) => removeCandidate(d, action.routeIndex, action.candidateIndex));
    case "addModel":
      return markDirty(state, addModel);
    case "updateModel":
      return markDirty(state, (d) => updateModel(d, action.modelIndex, action.field, action.value));
    case "removeModel":
      return markDirty(state, (d) => removeModel(d, action.modelIndex));
    case "applyProviderEdit":
      return markDirty(state, (d) => applyProviderEdit(d, action.edit));
    case "removeProvider":
      return markDirty(state, (d) => removeProvider(d, action.name));
    case "markClean":
      return { ...state, dirty: false };
  }
}

export interface DraftState {
  draft: Draft | null;
  dirty: boolean;
}

/** 初始状态：尚未从服务端同步任何草稿。 */
export function initialDraftState(): DraftState {
  return { draft: null, dirty: false };
}

/**
 * 修订号比对：保存发起时的修订号与当前修订号一致才视为「保存期间无并发编辑」。
 * 抽成纯函数以便单元测试；页面据此决定是否清除「未保存」标记并刷新列表。
 */
export function isRevisionCurrent(currentRevision: number, submittedRevision: number): boolean {
  return currentRevision === submittedRevision;
}
