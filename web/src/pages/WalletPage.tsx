/* 钱包余额、账本流水和管理员手工入账。 */

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { type FormEvent, useState } from "react";

import { DataList, type DataListColumn } from "@/components/data-list";
import { EmptyState } from "@/components/empty-state";
import { ErrorAlert } from "@/components/error-alert";
import { FormGrid } from "@/components/form-grid";
import { FormRow } from "@/components/form-row";
import { PageHeader } from "@/components/page-header";
import { Pagination } from "@/components/pagination";
import { StatusBadge, type StatusMeta } from "@/components/status-badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { errorDetail } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { formatDateTime, formatNumber } from "@/lib/datetime";
import { credits2yuan, yuan2credits } from "@/lib/money";
import { fetchUsage, type UsageRecord } from "@/lib/usage-api";
import { cn } from "@/lib/utils";
import { adminCredit, fetchBalance, fetchEntries, type LedgerEntryOut } from "@/lib/wallet-api";

const REASON_LABEL: Record<string, string> = {
  MANUAL_TOPUP: "手工入账",
  PAYMENT_TOPUP: "支付入账",
  MANUAL_ADJUST: "管理员调账",
  USAGE: "用量扣减",
};

/* 用量结算结果展示。 */
const OUTCOME_META: StatusMeta = {
  accepted: { label: "已扣费", variant: "secondary" },
  replayed: { label: "重投", variant: "outline" },
  pending: { label: "待结算", variant: "outline" },
  skipped_unbound: { label: "未绑定", variant: "outline" },
  skipped_free: { label: "零成本", variant: "outline" },
  skipped_insufficient: { label: "余额不足", variant: "destructive" },
};

/* API 不返回总数；满页时按可能还有下一页处理。 */
const PAGE_SIZE = 50;

const ENTRY_COLUMNS: DataListColumn<LedgerEntryOut>[] = [
  {
    key: "id",
    header: "流水号",
    cardPriority: 3,
    render: (entry) => (
      <span className="block max-w-28 truncate font-mono text-2xs" title={String(entry.id)}>
        {entry.id}
      </span>
    ),
  },
  {
    key: "amountCredits",
    header: "变动(元)",
    numeric: true,
    cardPriority: 2,
    render: (entry) => (
      <span
        className={cn(
          "font-medium",
          entry.amountCredits.startsWith("-") ? "text-destructive" : "text-success",
        )}
      >
        {entry.amountCredits.startsWith("-") ? "" : "+"}
        {credits2yuan(entry.amountCredits)}
      </span>
    ),
  },
  {
    key: "reason",
    header: "类型",
    cardPriority: 1,
    render: (entry) => REASON_LABEL[entry.reason] ?? entry.reason,
  },
  {
    key: "refId",
    header: "参考号",
    cardPriority: 4,
    render: (entry) => (
      <span className="block max-w-40 truncate font-mono text-2xs" title={entry.refId}>
        {entry.refId}
      </span>
    ),
  },
  {
    key: "note",
    header: "备注",
    cardPriority: 5,
    render: (entry) => entry.note ?? "—",
  },
  {
    key: "createdAt",
    header: "时间",
    cardPriority: 6,
    render: (entry) => formatDateTime(entry.createdAt),
  },
];

const USAGE_COLUMNS: DataListColumn<UsageRecord>[] = [
  {
    key: "modelAlias",
    header: "模型",
    cardPriority: 1,
    render: (usage) => (
      <span className="font-mono text-2xs" title={usage.modelAlias ?? usage.upstreamModel ?? "-"}>
        {usage.modelAlias ?? usage.upstreamModel ?? "-"}
      </span>
    ),
  },
  {
    key: "promptTokens",
    header: "Tokens(输入/输出)",
    numeric: true,
    cardPriority: 2,
    render: (usage) =>
      `${formatNumber(usage.promptTokens)} / ${formatNumber(usage.completionTokens)}`,
  },
  {
    key: "visionTokens",
    header: "视觉 Tokens",
    numeric: true,
    cardPriority: 3,
    render: (usage) => formatNumber(usage.visionTokens),
  },
  {
    key: "costCredits",
    header: "费用(元)",
    numeric: true,
    cardPriority: 4,
    render: (usage) => `¥${credits2yuan(usage.costCredits)}`,
  },
  {
    key: "finalOutcome",
    header: "结果",
    cardPriority: 5,
    render: (usage) => <StatusBadge meta={OUTCOME_META} value={usage.finalOutcome} />,
  },
  {
    key: "lastAttemptAt",
    header: "时间",
    cardPriority: 6,
    render: (usage) => formatDateTime(usage.lastAttemptAt),
  },
];

export default function WalletPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [amount, setAmount] = useState("");
  const [refId, setRefId] = useState("");
  const [success, setSuccess] = useState("");
  const [error, setError] = useState("");

  const balance = useQuery({ queryKey: ["wallet", "balance"], queryFn: fetchBalance });
  const entries = useQuery({
    queryKey: ["wallet", "entries", page],
    queryFn: () => fetchEntries(page, PAGE_SIZE),
  });
  const [usagePage, setUsagePage] = useState(0);
  const usage = useQuery({
    queryKey: ["wallet", "usage", usagePage],
    queryFn: () => fetchUsage(usagePage, PAGE_SIZE),
  });
  const usageItems = usage.data ?? [];
  const usagePageCount = usagePage + 1 + (usageItems.length >= PAGE_SIZE ? 1 : 0);

  const credit = useMutation({
    mutationFn: () =>
      adminCredit({
        subject: balance.data?.subject ?? "",
        amountCredits: yuan2credits(amount),
        ...(refId ? { refId } : {}),
      }),
    onSuccess: (out) => {
      setSuccess(`已入账,当前余额 ¥${credits2yuan(out.balanceCredits)}`);
      setError("");
      setAmount("");
      setRefId("");
      void queryClient.invalidateQueries({ queryKey: ["wallet"] });
    },
    onError: (err) => {
      setSuccess("");
      setError(errorDetail(err));
    },
  });

  function submitCredit(e: FormEvent) {
    e.preventDefault();
    setSuccess("");
    setError("");
    const yuan = parseFloat(amount);
    if (!Number.isFinite(yuan) || yuan <= 0) return;
    credit.mutate();
  }

  const items = entries.data ?? [];
  /* 内部页码从 0 开始，分页组件从 1 开始。 */
  const pageCount = page + 1 + (items.length >= PAGE_SIZE ? 1 : 0);

  return (
    <section className="space-y-6">
      <PageHeader title="钱包" />

      <Card>
        <CardHeader>
          <CardTitle>当前余额</CardTitle>
          <CardDescription>主体 {balance.data?.subject ?? "…"}</CardDescription>
        </CardHeader>
        <CardContent>
          {balance.isError ? (
            <ErrorAlert text={errorDetail(balance.error)} />
          ) : balance.isPending ? (
            <Skeleton className="h-9 w-32" />
          ) : (
            /* 长金额允许换行，避免撑破窄屏。 */
            <div className="text-2xl font-semibold break-all tabular-nums md:text-3xl">
              ¥{credits2yuan(balance.data?.balanceCredits ?? 0)}
            </div>
          )}
        </CardContent>
      </Card>

      {user?.role === "ADMIN" && (
        <Card>
          <CardHeader>
            <CardTitle>手工入账(管理员兜底)</CardTitle>
            <CardDescription>账本只增不改;重复提交不会重复入账</CardDescription>
          </CardHeader>
          <CardContent>
            <form onSubmit={submitCredit}>
              <FormGrid>
                <FormRow label="金额(元)" htmlFor="amount" className="md:w-40">
                  <Input
                    id="amount"
                    type="number"
                    inputMode="decimal"
                    step="0.01"
                    min="0"
                    value={amount}
                    onChange={(e) => setAmount(e.target.value)}
                    className="w-full"
                    required
                  />
                </FormRow>
                <FormRow label="参考号(可选,留空自动生成)" htmlFor="ref" className="md:w-56">
                  <Input
                    id="ref"
                    value={refId}
                    onChange={(e) => setRefId(e.target.value)}
                    className="w-full"
                    placeholder="选填,如手动补录的备注"
                  />
                </FormRow>
                <Button
                  type="submit"
                  className="h-11 w-full md:h-9 md:w-auto"
                  disabled={credit.isPending || !amount || !balance.data}
                >
                  {credit.isPending ? "提交中…" : "入账"}
                </Button>
                {error && <p className="text-sm text-destructive">{error}</p>}
                {success && <span className="text-sm text-muted-foreground">{success}</span>}
              </FormGrid>
            </form>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle>账本流水</CardTitle>
          <CardDescription>
            金额带正负:+ 为入账、- 为扣费;账本只增不改,重复提交不会重复入账
          </CardDescription>
        </CardHeader>
        <CardContent>
          {entries.isError ? (
            <ErrorAlert text={errorDetail(entries.error)} />
          ) : entries.isPending ? (
            <div className="space-y-2">
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
            </div>
          ) : (
            <>
              <DataList
                columns={ENTRY_COLUMNS}
                rows={items}
                rowKey={(entry) => entry.id}
                isEmpty={items.length === 0}
                emptyText="暂无流水"
                tableClassName="min-w-[1000px]"
              />
              <Pagination
                className="mt-3"
                page={page + 1}
                pageCount={pageCount}
                onPageChange={(p) => setPage(p - 1)}
              />
            </>
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>用量明细</CardTitle>
          <CardDescription>
            每次调用的模型、tokens 与费用明细,以及扣费结果;待结算与余额不足的行,充值后由系统自动补扣
          </CardDescription>
        </CardHeader>
        <CardContent>
          {usage.isError ? (
            <ErrorAlert text={errorDetail(usage.error)} />
          ) : usage.isPending ? (
            <div className="space-y-2">
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
            </div>
          ) : usageItems.length === 0 ? (
            <EmptyState>暂无用量</EmptyState>
          ) : (
            <>
              <DataList
                columns={USAGE_COLUMNS}
                rows={usageItems}
                rowKey={(usage) => usage.usageId}
                tableClassName="min-w-[1000px]"
              />
              <Pagination
                className="mt-3"
                page={usagePage + 1}
                pageCount={usagePageCount}
                onPageChange={(p) => setUsagePage(p - 1)}
              />
            </>
          )}
        </CardContent>
      </Card>
    </section>
  );
}
