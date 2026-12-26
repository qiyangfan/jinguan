import { describe, expect, it } from "vitest";

import { credits2yuan, yuan2credits } from "./money";

describe("yuan2credits", () => {
  it("普通金额精确换算", () => {
    expect(yuan2credits("1")).toBe(1_000_000_000);
    expect(yuan2credits("0.01")).toBe(10_000_000);
    expect(yuan2credits("12.34")).toBe(12_340_000_000);
    expect(yuan2credits("0")).toBe(0);
  });

  it("浮点易失真值不受 parseFloat 误差影响", () => {
    expect(yuan2credits("0.1")).toBe(100_000_000);
    expect(yuan2credits("0.3")).toBe(300_000_000);
    expect(yuan2credits("8.2")).toBe(8_200_000_000);
    expect(yuan2credits("1.234567890123")).toBe(1_234_567_890);
  });

  it("超过 9 位小数按第 10 位四舍五入", () => {
    expect(yuan2credits("0.1234567895")).toBe(123_456_790);
    expect(yuan2credits("0.0000000005")).toBe(1);
    expect(yuan2credits("0.0000000004")).toBe(0);
    expect(yuan2credits("0.9999999999")).toBe(1_000_000_000);
  });

  it("支持负数与首尾空白", () => {
    expect(yuan2credits("-0.5")).toBe(-500_000_000);
    expect(yuan2credits(" 2.5 ")).toBe(2_500_000_000);
  });
});

describe("credits2yuan", () => {
  it("千分位与尾零处理", () => {
    expect(credits2yuan("1000000000")).toBe("1.0");
    expect(credits2yuan("1234567890")).toBe("1.23456789");
    expect(credits2yuan("1500000000")).toBe("1.5");
    expect(credits2yuan(0)).toBe("0.0");
  });
});
