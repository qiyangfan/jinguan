import { describe, expect, it } from "vitest";

import type { TopologyPayload } from "@/lib/topology-api";

import { toDraft, toPayload } from "./convert";

describe("toDraft", () => {
  it("契约载荷转表单态：数字转字符串、drop_params 逗号连接", () => {
    const payload: TopologyPayload = {
      providers: [
        {
          name: "deepseek",
          adapter: "deepseek",
          base_url: "https://api.deepseek.com",
          keys: [{ env: "DEEPSEEK_API_KEY", weight: 2 }],
          weight: 3,
          priority: 1,
        },
      ],
      model_routes: {
        chat: [{ provider: "deepseek", model: "deepseek-chat", priority: 4, weight: 5 }],
      },
      models: [
        {
          provider: "deepseek",
          model: "deepseek-chat",
          drop_params: ["a", "b"],
          thinking_lock: true,
          max_output_tokens: 2048,
        },
      ],
    };
    expect(toDraft(payload)).toEqual({
      providers: payload.providers,
      routes: [
        {
          alias: "chat",
          candidates: [
            { provider: "deepseek", model: "deepseek-chat", priority: "4", weight: "5" },
          ],
        },
      ],
      models: [
        {
          provider: "deepseek",
          model: "deepseek-chat",
          drop_params: "a,b",
          thinking_lock: true,
          max_output_tokens: "2048",
        },
      ],
    });
  });
});

describe("toPayload", () => {
  it("表单态转契约载荷：trim 别名、过滤空别名路由", () => {
    const draft = {
      providers: [
        {
          name: "deepseek",
          adapter: "deepseek",
          base_url: "https://api.deepseek.com",
          keys: [{ env: "K", weight: 1 }],
          weight: 1,
          priority: 0,
        },
      ],
      routes: [
        {
          alias: " chat ",
          candidates: [{ provider: "deepseek", model: "m", priority: "1", weight: "2" }],
        },
        {
          alias: "  ",
          candidates: [{ provider: "deepseek", model: "m", priority: "0", weight: "0" }],
        },
      ],
      models: [
        {
          provider: "deepseek",
          model: "m",
          drop_params: " a , , b ",
          thinking_lock: false,
          max_output_tokens: "0",
        },
      ],
    };
    expect(toPayload(draft)).toEqual({
      providers: draft.providers,
      model_routes: {
        chat: [{ provider: "deepseek", model: "m", priority: 1, weight: 2 }],
      },
      models: [
        {
          provider: "deepseek",
          model: "m",
          drop_params: ["a", "b"],
          thinking_lock: false,
          max_output_tokens: 0,
        },
      ],
    });
  });

  it("非法数字字段回落为 0", () => {
    const draft = {
      providers: [],
      routes: [
        { alias: "r", candidates: [{ provider: "p", model: "m", priority: "x", weight: "" }] },
      ],
      models: [
        {
          provider: "p",
          model: "m",
          drop_params: "",
          thinking_lock: false,
          max_output_tokens: "no",
        },
      ],
    };
    expect(toPayload(draft)).toEqual({
      providers: [],
      model_routes: { r: [{ provider: "p", model: "m", priority: 0, weight: 0 }] },
      models: [
        { provider: "p", model: "m", drop_params: [], thinking_lock: false, max_output_tokens: 0 },
      ],
    });
  });
});
