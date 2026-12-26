import { cn } from "@/lib/utils";

/** 等宽长标识(流水号/订单号/审计 ID 等):截断 + 悬停提示。宽度用参数表达,默认 max-w-40。 */
export function MonoId({ value, maxWidth = "max-w-40" }: { value: string; maxWidth?: string }) {
  return (
    <span className={cn("block truncate font-mono text-2xs", maxWidth)} title={value}>
      {value}
    </span>
  );
}
