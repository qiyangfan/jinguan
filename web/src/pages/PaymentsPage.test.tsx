import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { listOrders, mockPay, type PaymentOrderSummary } from "@/lib/payment-api";
import { renderWithQuery } from "@/test/render";

import PaymentsPage from "./PaymentsPage";

vi.mock("@/lib/payment-api", () => ({
  createOrder: vi.fn(),
  listOrders: vi.fn(),
  mockPay: vi.fn(),
}));

const ORDER: PaymentOrderSummary = {
  orderId: "ord-1",
  subject: "sub-u1",
  amountCredits: "1000000000",
  currency: "CNY",
  status: "CREATED",
  createdAt: "2026-11-19T00:00:00Z",
  paidAt: null,
  expiresAt: "2026-11-19T01:00:00Z",
};

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(listOrders).mockResolvedValue([ORDER]);
  vi.mocked(mockPay).mockResolvedValue({ orderId: "ord-1", status: "PAID", replayed: false });
});

describe("PaymentsPage", () => {
  it("渲染订单及状态标签", async () => {
    renderWithQuery(<PaymentsPage />);

    expect((await screen.findAllByText("ord-1")).length).toBeGreaterThan(0);
    expect(screen.getAllByText("待支付").length).toBeGreaterThan(0);
    expect(screen.getAllByText("¥1.0").length).toBeGreaterThan(0);
  });

  it("点击模拟支付调用 mockPay", async () => {
    renderWithQuery(<PaymentsPage />);

    const [payButton] = await screen.findAllByRole("button", { name: "模拟支付" });
    if (!payButton) throw new Error("未找到模拟支付按钮");
    await userEvent.click(payButton);

    await waitFor(() => expect(mockPay).toHaveBeenCalledWith("ord-1"));
  });

  it("移动订单卡片保留状态对应的时间标签", async () => {
    const created = renderWithQuery(<PaymentsPage />);
    await screen.findAllByText("ord-1");
    const createdCards = created.container.querySelector<HTMLElement>(
      '[data-slot="data-list-cards"]',
    );
    expect(within(createdCards!).getByText("关单截止").tagName).toBe("DT");

    vi.mocked(listOrders).mockResolvedValue([
      { ...ORDER, status: "PAID", paidAt: "2026-11-19T00:30:00Z" },
    ]);
    const paid = renderWithQuery(<PaymentsPage />);
    await waitFor(() => {
      const paidCards = paid.container.querySelector<HTMLElement>('[data-slot="data-list-cards"]');
      expect(paidCards).not.toBeNull();
      expect(within(paidCards!).getByText("支付时间").tagName).toBe("DT");
    });
  });

  it("移动订单卡片菜单对当前订单执行模拟支付", async () => {
    const user = userEvent.setup();
    const { container } = renderWithQuery(<PaymentsPage />);
    await screen.findAllByText("ord-1");
    const cards = container.querySelector<HTMLElement>('[data-slot="data-list-cards"]');

    await user.click(within(cards!).getByRole("button", { name: "行操作" }));
    await user.click(await screen.findByRole("menuitem", { name: "模拟支付" }));

    await waitFor(() => expect(mockPay).toHaveBeenCalledWith("ord-1"));
  });

  it("订单为空时显示空态", async () => {
    vi.mocked(listOrders).mockResolvedValue([]);
    renderWithQuery(<PaymentsPage />);

    expect(await screen.findByText("暂无订单")).toBeInTheDocument();
  });
});
