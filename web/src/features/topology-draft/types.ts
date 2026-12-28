/* 渠道拓扑草稿的表单态类型；数字字段以字符串保存，避免输入中途格式化。 */

import type { ProviderDef } from "@/lib/topology-api";

/** 路由候选表单态。 */
interface CandidateRow {
  provider: string;
  model: string;
  priority: string;
  weight: string;
}

/** 能力目录表单态。 */
export interface ModelRow {
  provider: string;
  model: string;
  drop_params: string;
  thinking_lock: boolean;
  max_output_tokens: string;
}

/** 路由表单态，保存前转换为契约 Record。 */
interface RouteEntry {
  alias: string;
  candidates: CandidateRow[];
}

/** 拓扑整包的表单态草稿。 */
export interface Draft {
  providers: ProviderDef[];
  routes: RouteEntry[];
  models: ModelRow[];
}

/** 区分待删除对象，避免路由别名、供应商名或草稿行互相混淆。 */
export type PendingDelete =
  | { type: "provider" | "route"; value: string }
  | {
      type: "candidate";
      routeIndex: number;
      candidateIndex: number;
      routeAlias: string;
      value: string;
    }
  | { type: "model"; modelIndex: number; value: string }
  | null;

/** 供应商编辑表单态。 */
export interface ProviderFormState {
  name: string;
  adapter: string;
  base_url: string;
  weight: string;
  priority: string;
  keys: { env: string; weight: string }[];
}

/** 供应商表单态及其预设建议。 */
export interface ProviderEdit {
  original: string | null;
  form: ProviderFormState;
  presetModels: string[];
  presetVariants: { adapter: string; base_url: string }[];
}

/** 「添加供应商」的空白表单。 */
export const EMPTY_EDIT: ProviderEdit = {
  original: null,
  form: {
    name: "",
    adapter: "openai",
    base_url: "",
    weight: "1",
    priority: "0",
    keys: [{ env: "", weight: "1" }],
  },
  presetModels: [],
  presetVariants: [],
};
