/* 统一金额换算：1 元 = 1,000,000,000 credit；格式化使用 BigInt 避免浮点误差。 */

const CREDITS_PER_YUAN = 1_000_000_000n;

export function credits2yuan(credits: number | string): string {
  const n = BigInt(credits);
  const sign = n < 0n ? "-" : "";
  const abs = n < 0n ? -n : n;
  const yuan = abs / CREDITS_PER_YUAN;
  const rem = abs % CREDITS_PER_YUAN;
  const frac = rem.toString().padStart(9, "0").replace(/0+$/, "");
  return `${sign}${yuan.toLocaleString("en-US")}.${frac || "0"}`;
}

export function yuan2credits(yuan: string): number {
  // 按十进制字符串拆整数/小数部分用 BigInt 精确换算，不经 parseFloat，避免浮点误差（如 0.1、1.234567890123）。
  // 仅接受普通十进制字面量（表单 number 输入即此形态）；超过 9 位小数按第 10 位四舍五入。
  const text = yuan.trim();
  const negative = text.startsWith("-");
  const body = negative ? text.slice(1) : text;
  const [int = "0", frac = ""] = body.split(".");
  const frac9 = frac.padEnd(9, "0");
  let credits = BigInt(`${int || "0"}${frac9.slice(0, 9)}`);
  if ((frac9[9] ?? "0") >= "5") credits += 1n;
  return Number(negative ? -credits : credits);
}

export function yuanPerMillion2credits(yuanPerMillion: string): number {
  return Math.round(parseFloat(yuanPerMillion) * 1000);
}
