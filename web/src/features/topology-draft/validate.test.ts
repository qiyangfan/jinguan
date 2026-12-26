import { describe, expect, it } from "vitest";

import type { Draft, ProviderEdit } from "./types";
import {
  INT_DOMAIN_MAX,
  parseNonNegative,
  parsePositive,
  submitBlockedHint,
  validateDraft,
} from "./validate";

const VALID_DRAFT: Draft = {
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

function cloneDraft(): Draft {
  return JSON.parse(JSON.stringify(VALID_DRAFT)) as Draft;
}

describe("parsePositive / parseNonNegative", () => {
  it("接受边界内的正整数与非负整数", () => {
    expect(parsePositive("1")).toBe(1);
    expect(parsePositive(" 2 ")).toBe(2);
    expect(parseNonNegative("0")).toBe(0);
    expect(parseNonNegative(String(INT_DOMAIN_MAX))).toBe(INT_DOMAIN_MAX);
    expect(parsePositive(String(INT_DOMAIN_MAX))).toBe(INT_DOMAIN_MAX);
  });

  it("拒绝 0、负数、小数、非数字与超过 INT_DOMAIN_MAX 的值", () => {
    expect(parsePositive("0")).toBeNull();
    expect(parseNonNegative("-1")).toBeNull();
    expect(parseNonNegative("1.5")).toBeNull();
    expect(parseNonNegative("abc")).toBeNull();
    // Number("") === 0 是既有行为：空串按 0 处理，与重构前逐字一致。
    expect(parseNonNegative("")).toBe(0);
    expect(parsePositive(String(INT_DOMAIN_MAX + 1))).toBeNull();
    expect(parseNonNegative(String(INT_DOMAIN_MAX + 1))).toBeNull();
  });
});

describe("validateDraft", () => {
  it("合法草稿返回空串", () => {
    expect(validateDraft(cloneDraft())).toBe("");
  });

  it("供应商名称为空", () => {
    const draft = cloneDraft();
    draft.providers[0]!.name = "  ";
    expect(validateDraft(draft)).toBe("供应商名称不能为空");
  });

  it("供应商重名", () => {
    const draft = cloneDraft();
    draft.providers.push({ ...draft.providers[0]! });
    expect(validateDraft(draft)).toBe("供应商 deepseek 重复定义");
  });

  it("供应商 weight 越界", () => {
    const draft = cloneDraft();
    draft.providers[0]!.weight = 0;
    expect(validateDraft(draft)).toBe("供应商 deepseek 的 weight 必须 ≥ 1");
    draft.providers[0]!.weight = INT_DOMAIN_MAX + 1;
    expect(validateDraft(draft)).toBe("供应商 deepseek 的 weight 必须 ≥ 1");
  });

  it("供应商没有 env 引用", () => {
    const draft = cloneDraft();
    draft.providers[0]!.keys = [];
    expect(validateDraft(draft)).toBe("供应商 deepseek 至少需要一个 env 引用 key");
  });

  it("供应商 base_url 为空", () => {
    const draft = cloneDraft();
    draft.providers[0]!.base_url = " ";
    expect(validateDraft(draft)).toBe("供应商 deepseek 的 base_url 不能为空");
  });

  it("供应商存在空 env 引用名", () => {
    const draft = cloneDraft();
    draft.providers[0]!.keys[0]!.env = "";
    expect(validateDraft(draft)).toBe("供应商 deepseek 存在空的 env 引用名");
  });

  it("别名为空但存在候选", () => {
    const draft = cloneDraft();
    draft.routes[0]!.alias = "";
    expect(validateDraft(draft)).toBe("存在别名为空的路由,请填写别名或删除该路由");
  });

  it("别名为空且无候选则跳过(存在其他有效路由时)", () => {
    const draft = cloneDraft();
    draft.routes.push({
      alias: "code",
      candidates: [{ provider: "deepseek", model: "deepseek-coder", priority: "0", weight: "0" }],
    });
    draft.routes[0]!.alias = "";
    draft.routes[0]!.candidates = [];
    expect(validateDraft(draft)).toBe("");
  });

  it("路由别名重复", () => {
    const draft = cloneDraft();
    draft.routes.push({ alias: "chat", candidates: [] });
    expect(validateDraft(draft)).toBe("路由别名 chat 重复");
  });

  it("路由候选列表为空", () => {
    const draft = cloneDraft();
    draft.routes[0]!.candidates = [];
    expect(validateDraft(draft)).toBe("路由别名 chat 的候选列表不能为空");
  });

  it("路由引用未定义供应商", () => {
    const draft = cloneDraft();
    draft.routes[0]!.candidates[0]!.provider = "ghost";
    expect(validateDraft(draft)).toBe("路由 chat 引用了未定义的供应商 ghost");
  });

  it("路由候选模型名为空", () => {
    const draft = cloneDraft();
    draft.routes[0]!.candidates[0]!.model = " ";
    expect(validateDraft(draft)).toBe("路由 chat 存在空模型名");
  });

  it("路由候选 priority/weight 非法", () => {
    const draft = cloneDraft();
    draft.routes[0]!.candidates[0]!.priority = "1.5";
    expect(validateDraft(draft)).toBe("路由 chat 的 priority/weight 必须为非负整数");
  });

  it("没有有效路由时整包拒绝", () => {
    const draft = cloneDraft();
    draft.routes = [{ alias: " ", candidates: [] }];
    expect(validateDraft(draft)).toBe("model_routes 不能为空:至少需要一个路由别名");
  });

  it("能力目录引用未定义供应商", () => {
    const draft = cloneDraft();
    draft.models = [
      {
        provider: "ghost",
        model: "m1",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "0",
      },
    ];
    expect(validateDraft(draft)).toBe("能力目录 m1 引用了未定义的供应商 ghost");
  });

  it("能力目录空模型名", () => {
    const draft = cloneDraft();
    draft.models = [
      {
        provider: "deepseek",
        model: " ",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "0",
      },
    ];
    expect(validateDraft(draft)).toBe("能力目录存在空模型名");
  });

  it("能力目录 max_output_tokens 非法", () => {
    const draft = cloneDraft();
    draft.models = [
      {
        provider: "deepseek",
        model: "m1",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "-3",
      },
    ];
    expect(validateDraft(draft)).toBe(
      "能力目录 m1 的 max_output_tokens 必须为非负整数(0 = 不限制)",
    );
  });

  it("能力目录 (provider, model) 重复声明", () => {
    const draft = cloneDraft();
    draft.models = [
      {
        provider: "deepseek",
        model: "m1",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "0",
      },
      {
        provider: "deepseek",
        model: "m1",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "9",
      },
    ];
    expect(validateDraft(draft)).toBe("能力目录 deepseek/m1 重复声明");
  });

  it("能力目录判重按 trim 后模型名(报错文案保留原文)", () => {
    const draft = cloneDraft();
    draft.models = [
      {
        provider: "deepseek",
        model: "m1",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "0",
      },
      {
        provider: "deepseek",
        model: " m1",
        drop_params: "",
        thinking_lock: false,
        max_output_tokens: "9",
      },
    ];
    expect(validateDraft(draft)).toBe("能力目录 deepseek/ m1 重复声明");
  });
});

describe("submitBlockedHint", () => {
  const baseEdit = (): ProviderEdit => ({
    original: null,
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

  it("名称为空不拦截", () => {
    const edit = baseEdit();
    edit.form.name = "";
    expect(submitBlockedHint(edit, cloneDraft())).toBe("");
  });

  it("重名拦截;编辑自身不拦截", () => {
    const edit = baseEdit();
    expect(submitBlockedHint(edit, cloneDraft())).toBe("供应商 deepseek 已存在");
    edit.original = "deepseek";
    expect(submitBlockedHint(edit, cloneDraft())).toBe("");
  });

  it("weight/priority 非法拦截", () => {
    const edit = baseEdit();
    // 与原页面一致：重名检查先于 weight/priority。
    edit.form.name = "fresh-name";
    edit.form.weight = "0";
    expect(submitBlockedHint(edit, cloneDraft())).toBe("weight 必须 ≥ 1 的整数");
    edit.form.weight = "1";
    edit.form.priority = "-2";
    expect(submitBlockedHint(edit, cloneDraft())).toBe("priority 必须 ≥ 0 的整数");
  });

  it("全部 env 为空拦截", () => {
    const edit = baseEdit();
    edit.form.name = "fresh-name";
    edit.form.keys = [{ env: " ", weight: "1" }];
    expect(submitBlockedHint(edit, cloneDraft())).toBe("至少填写一个 env 引用名");
  });

  it("草稿未初始化时仅校验表单自身", () => {
    const edit = baseEdit();
    expect(submitBlockedHint(edit, null)).toBe("");
  });
});
