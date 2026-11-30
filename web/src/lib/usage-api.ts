/* 用量明细 API；响应字段在此收窄。 */

import { client, unwrap } from "./api";

export interface UsageRecord {
  id: string;
  usageId: string;
  keyId: string;
  modelAlias: string | null;
  upstreamModel: string | null;
  status: string | null;
  promptTokens: number;
  completionTokens: number;
  reasoningTokens: number;
  cachedTokens: number;
  visionTokens: number;
  costCredits: string;
  currency: string | null;
  subject: string | null;
  finalOutcome: string; // accepted | replayed | pending(待结算) | skipped_unbound | skipped_free | skipped_insufficient
  attempts: number;
  lastAttemptAt: string;
}

export function fetchUsage(page: number, size: number): Promise<UsageRecord[]> {
  return unwrap(client.GET("/wallet/usage", { params: { query: { page, size } } }));
}

/** 非计费用量聚合;按来源/租户/模型分桶,不跨来源合计。 */
export interface UsageAggregateFilter {
  from?: string;
  to?: string;
  source?: string;
  tenant?: string;
  subject?: string;
  model?: string;
}

export interface UsageAggregate {
  source: string;
  tenantKey: string;
  subject: string;
  model: string;
  metric: string;
  day: string;
  quantity: number;
}

export function fetchUsageAggregates(filter: UsageAggregateFilter = {}): Promise<UsageAggregate[]> {
  return unwrap(client.GET("/admin/usage-aggregates", { params: { query: filter } }));
}
