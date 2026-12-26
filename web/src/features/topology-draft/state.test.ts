import { describe, expect, it } from "vitest";

import { nextRouteAlias } from "./operations";
import { type DraftAction, draftReducer, initialDraftState, isRevisionCurrent } from "./state";
import type { Draft } from "./types";

const PAYLOAD = {
  providers: [
    {
      name: "deepseek",
      adapter: "deepseek",
      base_url: "https://api.deepseek.com",
      keys: [{ env: "DEEPSEEK_API_KEY", weight: 1 }],
      weight: 1,
      priority: 0,
    },
  ],
  model_routes: {
    chat: [{ provider: "deepseek", model: "deepseek-chat", priority: 0, weight: 1 }],
  },
  models: [],
};

function state() {
  const s = draftReducer(initialDraftState(), { type: "hydrate", payload: PAYLOAD });
  return { s, draft: s.draft as Draft };
}

describe("draftReducer", () => {
  it("hydrate 填充草稿且不置脏", () => {
    const s = state();
    expect(s.draft).not.toBeNull();
    expect(s.s.dirty).toBe(false);
  });

  it("markClean 清除未保存标记", () => {
    const base = state();
    const dirtied = draftReducer(base.s, { type: "addRoute" });
    expect(dirtied.dirty).toBe(true);
    expect(draftReducer(dirtied, { type: "markClean" }).dirty).toBe(false);
  });

  it("isRevisionCurrent 判断保存期间是否发生并发编辑", () => {
    expect(isRevisionCurrent(3, 3)).toBe(true);
    expect(isRevisionCurrent(4, 3)).toBe(false);
  });

  it("所有草稿动作都置脏", () => {
    const base = state();
    const actions: DraftAction[] = [
      { type: "addRoute" },
      { type: "updateRouteAlias", routeIndex: 0, alias: "x" },
      { type: "removeRoute", routeIndex: 0 },
      { type: "removeRouteByAlias", alias: "chat" },
      { type: "updateCandidate", routeIndex: 0, candidateIndex: 0, field: "weight", value: "2" },
      { type: "addCandidate", routeIndex: 0 },
      { type: "removeCandidate", routeIndex: 0, candidateIndex: 0 },
      { type: "addModel" },
      { type: "updateModel", modelIndex: 0, field: "max_output_tokens", value: "1" },
      { type: "removeModel", modelIndex: 0 },
      { type: "removeProvider", name: "deepseek" },
    ];
    for (const action of actions) {
      const next = draftReducer(base.s, action);
      expect(next.dirty).toBe(true);
    }
  });

  it("applyProviderEdit 也置脏", () => {
    const base = state();
    const next = draftReducer(base.s, {
      type: "applyProviderEdit",
      edit: {
        original: null,
        form: {
          name: "kimi",
          adapter: "openai",
          base_url: "u",
          weight: "1",
          priority: "0",
          keys: [],
        },
        presetModels: [],
        presetVariants: [],
      },
    });
    expect(next.dirty).toBe(true);
    expect(next.draft?.providers.map((p) => p.name)).toEqual(["deepseek", "kimi"]);
  });

  it("动作只改动草稿,不原地修改原状态", () => {
    const base = state();
    const next = draftReducer(base.s, { type: "addRoute" });
    expect(next.draft?.routes).toHaveLength(2);
    expect(next.dirty).toBe(true);
    expect(base.s.draft?.routes).toHaveLength(1);
    expect(base.s.dirty).toBe(false);
  });

  it("nextRouteAlias 生成递增别名", () => {
    expect(nextRouteAlias([])).toBe("new-alias-1");
    expect(nextRouteAlias([{ alias: "new-alias-1" }])).toBe("new-alias-2");
    expect(nextRouteAlias([{ alias: "x" }])).toBe("new-alias-1");
  });
});
