/* 价目管理 API。 */

import { client, unwrap } from "./api";
import type { components } from "./api-types.gen";

type Schemas = components["schemas"];
export type PricingUpsert = Schemas["UpsertReq"];

export interface TimeWindow {
  window: string;
  multiplier: string;
}

/**
 * 价目行的收窄视图（手写、按页面所需字段全必填）。
 * 与生成的 Schemas["PricingView"]（契约原形、全可选）同名异形，故改名 PricingRow 划清两者。
 */
export interface PricingRow {
  alias: string;
  source: string;
  currency: string;
  input: string;
  cached_input: string;
  output: string;
  timezone: string | null;
  time_windows: TimeWindow[];
  updated_at: string;
}

export function adminList(): Promise<PricingRow[]> {
  return unwrap(client.GET("/admin/pricing"));
}

export function upsert(
  alias: string,
  cmd: Omit<PricingUpsert, "reason"> & { reason: string },
): Promise<void> {
  return unwrap(client.PUT("/admin/pricing/{alias}", { params: { path: { alias } }, body: cmd }));
}

export function remove(alias: string, reason: string): Promise<void> {
  return unwrap(
    client.DELETE("/admin/pricing/{alias}", {
      params: { path: { alias } },
      body: { reason },
    }),
  );
}
