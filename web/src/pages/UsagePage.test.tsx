import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { fetchUsageAggregates } from "@/lib/usage-api";
import { renderWithQuery } from "@/test/render";

import UsagePage from "./UsagePage";

vi.mock("@/lib/usage-api", () => ({ fetchUsageAggregates: vi.fn() }));

const ROWS = [
  {
    source: "kongming",
    tenantKey: "t-agg",
    subject: "sub-agg",
    model: "qwen-max",
    metric: "llm.tokens",
    day: "2026-11-29",
    quantity: 1200,
  },
  {
    source: "kongming",
    tenantKey: "t-agg",
    subject: "sub-agg",
    model: "",
    metric: "bot.run",
    day: "2026-11-29",
    quantity: 2,
  },
];

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(fetchUsageAggregates).mockResolvedValue(ROWS);
});

describe("UsagePage", () => {
  it("按来源与模型展示聚合，不合并无来源总额", async () => {
    renderWithQuery(<UsagePage />);

    expect((await screen.findAllByText("qwen-max")).length).toBeGreaterThan(0);
    expect(screen.getAllByText("无模型").length).toBeGreaterThan(0);
    expect(screen.getAllByText("kongming").length).toBeGreaterThan(0);
    expect(screen.queryByText(/合计/)).not.toBeInTheDocument();
  });

  it("应用租户与模型筛选后重新查询", async () => {
    renderWithQuery(<UsagePage />);
    await screen.findAllByText("qwen-max");

    await userEvent.type(screen.getByPlaceholderText("如 t1"), "t-agg");
    await userEvent.type(screen.getByPlaceholderText("如 qwen-max"), "qwen-max");
    await userEvent.click(screen.getByRole("button", { name: "应用筛选" }));

    await waitFor(() =>
      expect(fetchUsageAggregates).toHaveBeenLastCalledWith({
        tenant: "t-agg",
        model: "qwen-max",
      }),
    );
  });
});
