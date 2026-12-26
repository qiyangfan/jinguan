import { describe, expect, it } from "vitest";

import {
  addCandidate,
  addModel,
  addRoute,
  applyProviderEdit,
  nextRouteAlias,
  providerDeleteBlockedHint,
  providerEditFromDef,
  removeCandidate,
  removeModel,
  removeRoute,
  removeRouteByAlias,
  updateCandidate,
  updateModel,
  updateRouteAlias,
} from "./operations";
import type { Draft, ProviderEdit } from "./types";

function makeDraft(): Draft {
  return {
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
    routes: [
      {
        alias: "chat",
        candidates: [{ provider: "deepseek", model: "deepseek-chat", priority: "0", weight: "1" }],
      },
    ],
    models: [],
  };
}

describe("nextRouteAlias", () => {
  it("生成 new-alias-N 递增别名", () => {
    expect(nextRouteAlias([{ alias: "chat" }])).toBe("new-alias-1");
    expect(nextRouteAlias([{ alias: "chat" }, { alias: "new-alias-1" }])).toBe("new-alias-2");
  });
});

describe("路由操作", () => {
  it("addRoute 追加默认指向第一个供应商的新路由", () => {
    const draft = addRoute(makeDraft());
    expect(draft.routes).toHaveLength(2);
    expect(draft.routes[1]).toEqual({
      alias: "new-alias-1",
      candidates: [{ provider: "deepseek", model: "", priority: "0", weight: "0" }],
    });
  });

  it("updateRouteAlias 只改指定下标", () => {
    const draft = updateRouteAlias(makeDraft(), 0, "code");
    expect(draft.routes[0]!.alias).toBe("code");
  });

  it("removeRoute 按下标删除", () => {
    expect(removeRoute(makeDraft(), 0).routes).toHaveLength(0);
  });

  it("removeRouteByAlias 别名重复时整组删除", () => {
    const draft = makeDraft();
    draft.routes.push({ alias: "chat", candidates: [] });
    expect(removeRouteByAlias(draft, "chat").routes).toHaveLength(0);
  });

  it("addCandidate 追加指向第一个供应商的空候选", () => {
    const draft = addCandidate(makeDraft(), 0);
    expect(draft.routes[0]!.candidates[1]).toEqual({
      provider: "deepseek",
      model: "",
      priority: "0",
      weight: "0",
    });
  });

  it("updateCandidate 更新指定候选的指定字段", () => {
    const draft = updateCandidate(makeDraft(), 0, 0, "weight", "3");
    expect(draft.routes[0]!.candidates[0]!.weight).toBe("3");
  });

  it("removeCandidate 删除指定候选", () => {
    expect(removeCandidate(makeDraft(), 0, 0).routes[0]!.candidates).toHaveLength(0);
  });
});

describe("能力目录操作", () => {
  it("addModel 追加指向第一个供应商的空行", () => {
    const draft = addModel(makeDraft());
    expect(draft.models).toHaveLength(1);
    expect(draft.models[0]).toEqual({
      provider: "deepseek",
      model: "",
      drop_params: "",
      thinking_lock: false,
      max_output_tokens: "0",
    });
  });

  it("updateModel 支持字符串与布尔字段", () => {
    const base = addModel(makeDraft());
    expect(updateModel(base, 0, "thinking_lock", true).models[0]!.thinking_lock).toBe(true);
    expect(updateModel(base, 0, "max_output_tokens", "4096").models[0]!.max_output_tokens).toBe(
      "4096",
    );
  });

  it("removeModel 删除指定行", () => {
    expect(removeModel(addModel(makeDraft()), 0).models).toHaveLength(0);
  });
});

describe("供应商编辑", () => {
  it("providerEditFromDef 生成整型字符串化表单态", () => {
    const edit = providerEditFromDef(makeDraft().providers[0]!);
    expect(edit).toEqual({
      original: "deepseek",
      form: {
        name: "deepseek",
        adapter: "deepseek",
        base_url: "https://api.deepseek.com",
        weight: "1",
        priority: "0",
        keys: [{ env: "DEEPSEEK_API_KEY", weight: "1" }],
      },
      presetModels: [],
      presetVariants: [],
    });
  });

  it("applyProviderEdit 新建供应商(trim 名称与端点、过滤空 env)", () => {
    const edit: ProviderEdit = {
      original: null,
      form: {
        name: " kimi ",
        adapter: "openai",
        base_url: " https://api.moonshot.cn/v1 ",
        weight: "2",
        priority: "1",
        keys: [{ env: " MOONSHOT_API_KEY ", weight: "1" }],
      },
      presetModels: [],
      presetVariants: [],
    };
    const draft = applyProviderEdit(makeDraft(), edit);
    expect(draft.providers[1]).toEqual({
      name: "kimi",
      adapter: "openai",
      base_url: "https://api.moonshot.cn/v1",
      keys: [{ env: "MOONSHOT_API_KEY", weight: 1 }],
      weight: 2,
      priority: 1,
    });
  });

  it("applyProviderEdit 改名时级联路由候选与能力目录引用", () => {
    const base = makeDraft();
    base.models.push({
      provider: "deepseek",
      model: "deepseek-chat",
      drop_params: "",
      thinking_lock: false,
      max_output_tokens: "0",
    });
    const def = providerEditFromDef(base.providers[0]!);
    const edit: ProviderEdit = { ...def, form: { ...def.form, name: "ds" } };
    const draft = applyProviderEdit(base, edit);
    expect(draft.providers[0]!.name).toBe("ds");
    expect(draft.routes[0]!.candidates[0]!.provider).toBe("ds");
    expect(draft.models[0]!.provider).toBe("ds");
  });

  it("applyProviderEdit 名称不变时不动级联引用", () => {
    const def = providerEditFromDef(makeDraft().providers[0]!);
    const edit: ProviderEdit = { ...def, form: { ...def.form, weight: "5" } };
    const draft = applyProviderEdit(makeDraft(), edit);
    expect(draft.providers[0]!.weight).toBe(5);
    expect(draft.routes[0]!.candidates[0]!.provider).toBe("deepseek");
  });

  it("applyProviderEdit 预设建议模型按最终名判重后回填", () => {
    const base = makeDraft();
    base.models.push({
      provider: "deepseek",
      model: "deepseek-chat",
      drop_params: "",
      thinking_lock: false,
      max_output_tokens: "0",
    });
    const edit: ProviderEdit = {
      ...providerEditFromDef(base.providers[0]!),
      presetModels: ["deepseek-chat", "deepseek-reasoner"],
    };
    const draft = applyProviderEdit(base, edit);
    expect(draft.models.map((m) => m.model)).toEqual(["deepseek-chat", "deepseek-reasoner"]);
  });
});

describe("providerDeleteBlockedHint", () => {
  it("被路由引用时给阻断提示", () => {
    expect(providerDeleteBlockedHint(makeDraft(), "deepseek")).toBe(
      "供应商 deepseek 仍被模型路由或能力目录引用,请先清理对应引用再删除",
    );
  });

  it("未被引用时返回空串", () => {
    expect(providerDeleteBlockedHint(makeDraft(), "ghost")).toBe("");
  });
});
