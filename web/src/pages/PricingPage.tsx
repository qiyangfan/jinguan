/*
 * 录入与展示用元/百万 tokens；存储用 credit/token（1000 credit/token = 1 元/百万）；
 * 下发为最多 9 位小数的元/token。
 */

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { type FormEvent, useState } from "react";

import { ReasonActionDialog } from "@/components/control/reason-action-dialog";
import { DataList, type DataListAction, type DataListColumn } from "@/components/data-list";
import { ErrorAlert } from "@/components/error-alert";
import { FormGrid } from "@/components/form-grid";
import { FormRow } from "@/components/form-row";
import { PageHeader } from "@/components/page-header";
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
import { Textarea } from "@/components/ui/textarea";
import { errorDetail } from "@/lib/api";
import { yuanPerMillion2credits } from "@/lib/money";
import type { PricingView, TimeWindow } from "@/lib/pricing-api";
import { adminList, remove, upsert } from "@/lib/pricing-api";

interface UpsertForm {
  alias: string;
  currency: string;
  inputCredits: string;
  cachedInputCredits: string;
  outputCredits: string;
  timezone: string;
  windows: TimeWindow[];
  reason: string;
}

/** 仅支持数据面接受的 UTC 或 ±HH:MM 固定偏移。 */
const TIMEZONES = [
  { value: "UTC", label: "UTC(协调世界时)" },
  { value: "+08:00", label: "UTC+08:00(北京、新加坡)" },
  { value: "+09:00", label: "UTC+09:00(东京、首尔)" },
  { value: "+07:00", label: "UTC+07:00(曼谷、雅加达)" },
  { value: "+05:30", label: "UTC+05:30(印度)" },
  { value: "-05:00", label: "UTC-05:00(美东)" },
  { value: "-08:00", label: "UTC-08:00(美西)" },
];

const EMPTY: UpsertForm = {
  alias: "",
  currency: "CNY",
  inputCredits: "",
  cachedInputCredits: "0",
  outputCredits: "",
  timezone: "+08:00",
  windows: [],
  reason: "",
};

/** 最多 4 位小数；取值范围 (0,10] 在提交时另行校验。 */
const MULTIPLIER_RE = /^\d+(\.\d{1,4})?$/;

/** 起点须早于 24:00，终点可为 24:00；相同起止无效，终点较早表示跨午夜。 */
function validWindow(s: string): boolean {
  const m = /^(\d{2}):(\d{2})-(\d{2}):(\d{2})$/.exec(s);
  if (!m) return false;
  const [h1, m1, h2, m2] = [Number(m[1]), Number(m[2]), Number(m[3]), Number(m[4])];
  const startOk = h1 < 24 && m1 < 60;
  const endOk = (h2 < 24 && m2 < 60) || (h2 === 24 && m2 === 0);
  return startOk && endOk && h1 * 60 + m1 !== h2 * 60 + m2;
}

/** 将元/token 转为元/百万 tokens，并取整消除浮点尾差。 */
function contract2Million(s: string): number {
  return Math.round(parseFloat(s) * 1_000_000);
}

/** 未知币种显示原代码。 */
function currencySymbol(c: string): string {
  if (c === "CNY") return "¥";
  if (c === "USD") return "$";
  return `${c} `;
}

const PRICING_COLUMNS: DataListColumn<PricingView>[] = [
  {
    key: "alias",
    header: "别名",
    cardPriority: 1,
    render: (pricing) => <span title={pricing.alias}>{pricing.alias}</span>,
  },
  {
    key: "currency",
    header: "币种",
    cardPriority: 2,
    render: (pricing) => <Badge variant="outline">{pricing.currency}</Badge>,
  },
  {
    key: "input",
    header: "输入单价(元 / 百万 tokens)",
    numeric: true,
    cardPriority: 3,
    render: (pricing) => `${currencySymbol(pricing.currency)}${contract2Million(pricing.input)}`,
  },
  {
    key: "cached_input",
    header: "缓存输入单价(元 / 百万 tokens)",
    numeric: true,
    cardPriority: 4,
    render: (pricing) =>
      `${currencySymbol(pricing.currency)}${contract2Million(pricing.cached_input)}`,
  },
  {
    key: "output",
    header: "输出单价(元 / 百万 tokens)",
    numeric: true,
    cardPriority: 5,
    render: (pricing) => `${currencySymbol(pricing.currency)}${contract2Million(pricing.output)}`,
  },
  {
    key: "time_windows",
    header: "分时段",
    cardPriority: 6,
    render: (pricing) =>
      pricing.time_windows.length === 0
        ? "—"
        : pricing.time_windows.map((window) => `${window.window}×${window.multiplier}`).join(", "),
  },
];

export default function PricingPage() {
  const queryClient = useQueryClient();
  const list = useQuery({ queryKey: ["pricing"], queryFn: adminList });
  const [form, setForm] = useState<UpsertForm>(EMPTY);
  const [error, setError] = useState("");
  const [pendingDelete, setPendingDelete] = useState<string | null>(null);

  const upsertMut = useMutation({
    mutationFn: () =>
      upsert(form.alias, {
        currency: form.currency,
        inputCredits: yuanPerMillion2credits(form.inputCredits),
        cachedInputCredits: yuanPerMillion2credits(form.cachedInputCredits),
        outputCredits: yuanPerMillion2credits(form.outputCredits),
        ...(form.timezone ? { timezone: form.timezone } : {}),
        timeWindows: form.windows.map((w) => ({
          window: w.window.trim(),
          multiplier: w.multiplier.trim(),
        })),
        reason: form.reason.trim(),
      }),
    onSuccess: () => {
      setError("");
      setForm(EMPTY);
      void queryClient.invalidateQueries({ queryKey: ["pricing"] });
    },
    onError: (err) => setError(errorDetail(err)),
  });

  const removeMut = useMutation({
    mutationFn: ({ alias, reason }: { alias: string; reason: string }) => remove(alias, reason),
    onSuccess: () => {
      setError("");
      void queryClient.invalidateQueries({ queryKey: ["pricing"] });
    },
    onError: (err) => setError(errorDetail(err)),
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    setError("");
    // 提前拦截数据面会静默忽略的无效时段或倍率。
    const bad = form.windows.find((w) => {
      if (!validWindow(w.window.trim())) return true;
      const n = parseFloat(w.multiplier.trim());
      return !MULTIPLIER_RE.test(w.multiplier.trim()) || !(n > 0 && n <= 10);
    });
    if (bad) {
      setError(
        "分时段窗口须为 HH:MM-HH:MM(如 21:00-24:00),倍率须大于 0 且不超过 10、最多 4 位小数(如 1.5)",
      );
      return;
    }
    if (!form.reason.trim()) {
      setError("请填写变更原因，将写入审计");
      return;
    }
    upsertMut.mutate();
  }

  function editExisting(v: PricingView) {
    setForm({
      alias: v.alias,
      currency: v.currency,
      inputCredits: String(contract2Million(v.input)),
      cachedInputCredits: String(contract2Million(v.cached_input)),
      outputCredits: String(contract2Million(v.output)),
      timezone: v.timezone ?? "",
      windows: [...v.time_windows],
      reason: "",
    });
  }
  const pricingActions: DataListAction<PricingView>[] = [
    { label: "编辑", onSelect: editExisting },
    {
      label: "删除",
      onSelect: (pricing) => setPendingDelete(pricing.alias),
      destructive: true,
    },
  ];

  /* 保留历史时区值，避免编辑时意外丢失。 */
  const timezoneOptions =
    form.timezone && !TIMEZONES.some((t) => t.value === form.timezone)
      ? [...TIMEZONES, { value: form.timezone, label: form.timezone }]
      : TIMEZONES;

  return (
    <section className="space-y-6">
      <PageHeader title="价目管理" />
      {error && <p className="text-sm text-destructive">{error}</p>}

      <Card>
        <CardHeader>
          <CardTitle>价目录入 / 编辑</CardTitle>
          <CardDescription>
            单价按每百万 tokens 计;分时段倍率大于 0 且不超过 10(最多 4 位小数,如
            1.5);保存后约一分钟内自动生效
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={submit} className="space-y-4">
            <FormGrid>
              <FormRow label="模型别名" htmlFor="alias" className="md:w-48">
                <Input
                  id="alias"
                  value={form.alias}
                  onChange={(e) => setForm({ ...form, alias: e.target.value })}
                  className="w-full"
                  required
                />
              </FormRow>
              <FormRow
                label="币种"
                htmlFor="currency"
                help="价目币种;数据面目前支持 CNY(人民币)与 USD(美元)"
                className="md:w-36"
              >
                <Select
                  value={form.currency}
                  onValueChange={(v) => setForm({ ...form, currency: v })}
                >
                  <SelectTrigger id="currency" className="w-full">
                    <SelectValue placeholder="选择币种" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="CNY">CNY(人民币)</SelectItem>
                    <SelectItem value="USD">USD(美元)</SelectItem>
                  </SelectContent>
                </Select>
              </FormRow>
              <FormRow
                label="输入单价(元 / 百万 tokens)"
                htmlFor="inputCredits"
                help="每百万 tokens 收取的金额;系统以十亿分之一元(credit/token)存储,无需换算"
                className="md:w-32"
              >
                <Input
                  id="inputCredits"
                  type="number"
                  inputMode="decimal"
                  min="0"
                  value={form.inputCredits}
                  onChange={(e) => setForm({ ...form, inputCredits: e.target.value })}
                  className="w-full"
                  required
                />
              </FormRow>
              <FormRow
                label="缓存输入单价(元 / 百万 tokens)"
                htmlFor="cachedInputCredits"
                help="命中缓存的输入 tokens 适用此价;每百万 tokens 收取的金额,0 表示与输入同价"
                className="md:w-32"
              >
                <Input
                  id="cachedInputCredits"
                  type="number"
                  inputMode="decimal"
                  min="0"
                  value={form.cachedInputCredits}
                  onChange={(e) => setForm({ ...form, cachedInputCredits: e.target.value })}
                  className="w-full"
                />
              </FormRow>
              <FormRow
                label="输出单价(元 / 百万 tokens)"
                htmlFor="outputCredits"
                help="每百万 tokens 收取的金额;系统以十亿分之一元(credit/token)存储,无需换算"
                className="md:w-32"
              >
                <Input
                  id="outputCredits"
                  type="number"
                  inputMode="decimal"
                  min="0"
                  value={form.outputCredits}
                  onChange={(e) => setForm({ ...form, outputCredits: e.target.value })}
                  className="w-full"
                  required
                />
              </FormRow>
              <FormRow
                label="时区"
                htmlFor="timezone"
                help="分时段窗口按此时区判断;仅支持固定偏移(UTC 或 ±HH:MM),有夏令时的地区请按实际偏移填写;留空按 UTC"
                className="md:w-56"
              >
                <Select
                  value={form.timezone || undefined}
                  onValueChange={(v) => setForm({ ...form, timezone: v })}
                >
                  <SelectTrigger id="timezone" className="w-full">
                    <SelectValue placeholder="未设置(按 UTC)" />
                  </SelectTrigger>
                  <SelectContent>
                    {timezoneOptions.map((t) => (
                      <SelectItem key={t.value} value={t.value}>
                        {t.label}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </FormRow>
            </FormGrid>

            <FormRow
              label="分时段倍率"
              help="时段窗格式 HH:MM-HH:MM:起点须早于 24:00,终点可到 24:00,起止相同无效,终点早于起点表示跨零点窗口;倍率大于 0 且不超过 10,最多 4 位小数,如 1.5(高峰 1.5 倍、低谷 0.8 倍)"
            >
              {form.windows.map((w, i) => (
                <div key={i} className="flex flex-col gap-2 md:flex-row md:items-center">
                  <Input
                    value={w.window}
                    onChange={(e) =>
                      setForm({
                        ...form,
                        windows: form.windows.map((x, j) =>
                          j === i ? { ...x, window: e.target.value } : x,
                        ),
                      })
                    }
                    className="w-full md:w-40"
                    placeholder="21:00-24:00"
                    aria-label={`第 ${i + 1} 档时段窗口`}
                  />
                  <div className="flex items-center gap-2">
                    <Input
                      value={w.multiplier}
                      onChange={(e) =>
                        setForm({
                          ...form,
                          windows: form.windows.map((x, j) =>
                            j === i ? { ...x, multiplier: e.target.value } : x,
                          ),
                        })
                      }
                      className="w-full md:w-28"
                      inputMode="decimal"
                      placeholder="1.5"
                      aria-label={`第 ${i + 1} 档倍率`}
                    />
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      className="h-11 px-4 md:h-8"
                      onClick={() =>
                        setForm({ ...form, windows: form.windows.filter((_, j) => j !== i) })
                      }
                    >
                      移除
                    </Button>
                  </div>
                </div>
              ))}
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-11 px-4 md:h-8"
                onClick={() =>
                  setForm({ ...form, windows: [...form.windows, { window: "", multiplier: "1" }] })
                }
              >
                + 加一档
              </Button>
            </FormRow>

            <FormRow
              label="变更原因"
              htmlFor="pricing-reason"
              help="说明为什么执行这次变更，将写入审计；必填"
            >
              <Textarea
                id="pricing-reason"
                value={form.reason}
                onChange={(e) => setForm({ ...form, reason: e.target.value })}
                maxLength={512}
                placeholder="如：接入新模型、调整高峰倍率"
              />
            </FormRow>

            <Button
              type="submit"
              className="h-11 w-full md:h-9 md:w-auto"
              disabled={upsertMut.isPending || !form.reason.trim()}
            >
              {upsertMut.isPending ? "保存中…" : "保存"}
            </Button>
          </form>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>现有效期目</CardTitle>
          <CardDescription>单价精确到小数点后 6 位;点「编辑」可回填表单修改</CardDescription>
        </CardHeader>
        <CardContent>
          {list.isError ? (
            <ErrorAlert text={errorDetail(list.error)} />
          ) : list.isPending ? (
            <div className="space-y-2">
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
              <Skeleton className="h-10" />
            </div>
          ) : (
            <>
              <DataList
                columns={PRICING_COLUMNS}
                rows={list.data ?? []}
                rowKey={(pricing) => pricing.alias}
                actions={pricingActions}
                isEmpty={(list.data ?? []).length === 0}
                emptyText="暂无价目"
                tableClassName="min-w-[1000px]"
              />
            </>
          )}
        </CardContent>
      </Card>

      {pendingDelete !== null ? (
        <ReasonActionDialog
          title="删除价目"
          description={`确认删除「${pendingDelete}」的价目？删除后约一分钟内数据面即按删除后价目生效，操作不可撤销。`}
          confirmLabel="删除"
          pending={removeMut.isPending}
          onCancel={() => setPendingDelete(null)}
          onConfirm={(reason) => {
            if (pendingDelete) removeMut.mutate({ alias: pendingDelete, reason });
            setPendingDelete(null);
          }}
        />
      ) : null}
    </section>
  );
}
