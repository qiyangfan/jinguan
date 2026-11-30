/* 用量观测：按来源/租户/模型查看非计费事件聚合，与钱包计费明细分离。 */

import { useQuery } from "@tanstack/react-query";
import { useState } from "react";

import { EmptyState } from "@/components/empty-state";
import { ErrorAlert } from "@/components/error-alert";
import { FieldLabel } from "@/components/field-label";
import { MobileCard } from "@/components/mobile-card";
import { PageHeader } from "@/components/page-header";
import { Pagination } from "@/components/pagination";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { errorDetail } from "@/lib/api";
import { formatNumber } from "@/lib/datetime";
import {
  fetchUsageAggregates,
  type UsageAggregate,
  type UsageAggregateFilter,
} from "@/lib/usage-api";

const PAGE_SIZE = 20;

interface FilterDraft {
  source: string;
  tenant: string;
  model: string;
}

const EMPTY_DRAFT: FilterDraft = { source: "all", tenant: "", model: "" };

function toFilter(draft: FilterDraft): UsageAggregateFilter {
  const filter: UsageAggregateFilter = {};
  if (draft.source !== "all") filter.source = draft.source;
  const tenant = draft.tenant.trim();
  if (tenant) filter.tenant = tenant;
  const model = draft.model.trim();
  if (model) filter.model = model;
  return filter;
}

/* 空模型 = 产品事件；展示时明确标注，避免与模型级 LLM 用量混淆。 */
function modelLabel(model: string): string {
  return model || "无模型";
}

export default function UsagePage() {
  const [draft, setDraft] = useState<FilterDraft>(EMPTY_DRAFT);
  const [filter, setFilter] = useState<UsageAggregateFilter>({});
  const [page, setPage] = useState(0);
  const aggregates = useQuery({
    queryKey: ["usage", "aggregates", filter],
    queryFn: () => fetchUsageAggregates(filter),
  });

  const items = aggregates.data ?? [];
  const pageCount = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
  const current = Math.min(page, pageCount - 1);
  const rows = items.slice(current * PAGE_SIZE, (current + 1) * PAGE_SIZE);

  function applyFilter() {
    setPage(0);
    setFilter(toFilter(draft));
  }

  return (
    <section className="space-y-6">
      <PageHeader
        title="用量观测"
        description="非计费事件按来源/租户/模型分桶展示;计费明细见钱包页,不合并为无来源总额。"
      />

      <Card>
        <CardHeader>
          <CardTitle>筛选</CardTitle>
          <CardDescription>
            直连 LLM 事件来自调用方,产品事件来自 kongming;各来源独立计数
          </CardDescription>
        </CardHeader>
        <CardContent>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div className="grid gap-1">
              <FieldLabel
                htmlFor="usage-source"
                help="按上报服务过滤;各来源独立计数,不做跨来源合计。"
              >
                来源
              </FieldLabel>
              <Select
                value={draft.source}
                onValueChange={(source) => setDraft({ ...draft, source })}
              >
                <SelectTrigger id="usage-source" className="h-11 w-full md:h-9">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="all">全部来源</SelectItem>
                  <SelectItem value="kongming">kongming</SelectItem>
                  <SelectItem value="muniu">muniu</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="grid gap-1">
              <FieldLabel htmlFor="usage-tenant" help="租户键;留空表示全部租户。">
                租户
              </FieldLabel>
              <Input
                id="usage-tenant"
                className="h-11 md:h-9"
                value={draft.tenant}
                onChange={(e) => setDraft({ ...draft, tenant: e.target.value })}
                placeholder="如 t1"
              />
            </div>
            <div className="grid gap-1">
              <FieldLabel htmlFor="usage-model" help="模型名;产品事件无模型,LLM 用量按模型分桶。">
                模型
              </FieldLabel>
              <Input
                id="usage-model"
                className="h-11 md:h-9"
                value={draft.model}
                onChange={(e) => setDraft({ ...draft, model: e.target.value })}
                placeholder="如 qwen-max"
              />
            </div>
            <div className="flex items-end">
              <Button className="h-11 w-full md:h-9" variant="secondary" onClick={applyFilter}>
                应用筛选
              </Button>
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>用量聚合</CardTitle>
          <CardDescription>
            近 30 天(默认)按日聚合;每条记录带来源标签,不展示跨来源总额
          </CardDescription>
        </CardHeader>
        <CardContent>
          {aggregates.isError ? (
            <ErrorAlert text={errorDetail(aggregates.error)} />
          ) : aggregates.isPending ? (
            <div className="space-y-2">
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
            </div>
          ) : items.length === 0 ? (
            <EmptyState>暂无用量聚合</EmptyState>
          ) : (
            <>
              {/* 移动端列表 */}
              <div className="space-y-2 md:hidden">
                {rows.map((row) => (
                  <UsageMobileCard key={rowKey(row)} row={row} />
                ))}
              </div>

              {/* 桌面表格 */}
              <div className="hidden md:block">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>来源</TableHead>
                      <TableHead>租户</TableHead>
                      <TableHead>主体</TableHead>
                      <TableHead>模型</TableHead>
                      <TableHead>指标</TableHead>
                      <TableHead>日期</TableHead>
                      <TableHead className="text-right">数量</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {rows.map((row) => (
                      <TableRow key={rowKey(row)}>
                        <TableCell>
                          <Badge variant="secondary">{row.source}</Badge>
                        </TableCell>
                        <TableCell>{row.tenantKey || "—"}</TableCell>
                        <TableCell>
                          <span className="block max-w-32 truncate" title={row.subject}>
                            {row.subject || "—"}
                          </span>
                        </TableCell>
                        <TableCell className="font-mono text-2xs">
                          {modelLabel(row.model)}
                        </TableCell>
                        <TableCell className="font-mono text-2xs">{row.metric}</TableCell>
                        <TableCell>{row.day}</TableCell>
                        <TableCell className="text-right tabular-nums">
                          {formatNumber(row.quantity)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>
              <Pagination
                className="mt-3"
                page={current + 1}
                pageCount={pageCount}
                onPageChange={(next) => setPage(next - 1)}
              />
            </>
          )}
        </CardContent>
      </Card>
    </section>
  );
}

function rowKey(row: UsageAggregate): string {
  // 维度值可能含分隔符，用 JSON 数组保证 React key 唯一。
  return JSON.stringify([row.source, row.tenantKey, row.subject, row.model, row.metric, row.day]);
}

function UsageMobileCard({ row }: { row: UsageAggregate }) {
  return (
    <MobileCard
      headline={<span className="font-mono">{modelLabel(row.model)}</span>}
      headlineClassName="truncate"
      headlineEnd={<Badge variant="secondary">{row.source}</Badge>}
      rows={[
        { label: "租户", value: row.tenantKey || "—" },
        { label: "主体", value: row.subject || "—", valueClassName: "font-mono text-2xs" },
        { label: "指标", value: row.metric, valueClassName: "font-mono text-2xs" },
        { label: "日期", value: row.day },
        { label: "数量", value: formatNumber(row.quantity), valueClassName: "tabular-nums" },
      ]}
    />
  );
}
