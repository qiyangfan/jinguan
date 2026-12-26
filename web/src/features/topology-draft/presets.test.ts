import { describe, expect, it } from "vitest";

import type { ProviderPreset } from "@/lib/topology-api";

import { mergeByVendor } from "./presets";

function preset(overrides: Partial<ProviderPreset>): ProviderPreset {
  return {
    name: "vendor",
    display_name: "厂商",
    adapter: "openai",
    base_url: "https://api.vendor.com",
    env_suggestion: "VENDOR_API_KEY",
    models: [],
    website: "https://vendor.com",
    region: "cn",
    note: "",
    ...overrides,
  };
}

describe("mergeByVendor", () => {
  it("非分支预设单独成组", () => {
    const vendors = mergeByVendor([
      preset({ name: "deepseek", display_name: "DeepSeek", adapter: "deepseek" }),
    ]);
    expect(vendors).toHaveLength(1);
    expect(vendors[0]).toMatchObject({
      name: "deepseek",
      display_name: "DeepSeek",
      variants: [{ adapter: "deepseek", base_url: "https://api.vendor.com" }],
    });
  });

  it("anthropic 分支并入同厂商并清洗显示名", () => {
    const vendors = mergeByVendor([
      preset({ name: "moonshot", display_name: "Kimi(月之暗面)" }),
      preset({
        name: "moonshot-anthropic",
        display_name: "Kimi(月之暗面) · Anthropic 分支",
        adapter: "anthropic",
        base_url: "https://api.moonshot.cn/anthropic",
      }),
    ]);
    expect(vendors).toHaveLength(1);
    expect(vendors[0]!.name).toBe("moonshot");
    expect(vendors[0]!.display_name).toBe("Kimi(月之暗面)");
    expect(vendors[0]!.variants).toEqual([
      { adapter: "openai", base_url: "https://api.vendor.com" },
      { adapter: "anthropic", base_url: "https://api.moonshot.cn/anthropic" },
    ]);
  });

  it("不带 -anthropic 后缀的 anthropic 预设不算分支", () => {
    const vendors = mergeByVendor([preset({ name: "anthropic", adapter: "anthropic" })]);
    expect(vendors).toHaveLength(1);
    expect(vendors[0]!.name).toBe("anthropic");
  });

  it("-anthropic 后缀但适配器不符不算分支", () => {
    const vendors = mergeByVendor([
      preset({ name: "x-anthropic", adapter: "openai" }),
      preset({ name: "x", display_name: "X" }),
    ]);
    expect(vendors).toHaveLength(2);
    expect(vendors.map((v) => v.name)).toEqual(["x-anthropic", "x"]);
  });

  it("保持首次出现的顺序", () => {
    const vendors = mergeByVendor([
      preset({ name: "b" }),
      preset({ name: "a" }),
      preset({ name: "b-anthropic", adapter: "anthropic" }),
    ]);
    expect(vendors.map((v) => v.name)).toEqual(["b", "a"]);
  });
});
