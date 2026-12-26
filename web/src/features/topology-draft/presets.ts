/* 官方供应商预设按厂商分组；anthropic 协议分支并入同一厂商的协议变体。 */

import type { ProviderPreset } from "@/lib/topology-api";

/** 同一厂商的多个协议端点。 */
export interface VendorPreset {
  name: string;
  display_name: string;
  region: string;
  env_suggestion: string;
  models: string[];
  note: string;
  variants: { adapter: string; base_url: string }[];
}

/** 将 anthropic 端点合并为厂商的协议变体。 */
export function mergeByVendor(presets: ProviderPreset[]): VendorPreset[] {
  const byName = new Map<string, VendorPreset>();
  const out: VendorPreset[] = [];
  for (const p of presets) {
    const isBranch = p.name.endsWith("-anthropic") && p.adapter === "anthropic";
    const baseName = isBranch ? p.name.slice(0, -"-anthropic".length) : p.name;
    let vendor = byName.get(baseName);
    if (!vendor) {
      vendor = {
        name: baseName,
        display_name: p.display_name.replace(" · Anthropic 分支", ""),
        region: p.region,
        env_suggestion: p.env_suggestion,
        models: p.models,
        note: p.note,
        variants: [],
      };
      byName.set(baseName, vendor);
      out.push(vendor);
    }
    vendor.variants.push({ adapter: p.adapter, base_url: p.base_url });
  }
  return out;
}
