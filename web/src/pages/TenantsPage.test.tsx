import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { fetchConsoleConfig, fetchTenants, type TenantView } from "@/lib/control-api";
import { renderWithQuery } from "@/test/render";

import TenantsPage from "./TenantsPage";

vi.mock("@/lib/control-api", () => ({
  fetchTenants: vi.fn(),
  fetchConsoleConfig: vi.fn(),
  createTenant: vi.fn(),
  addMember: vi.fn(),
  changeTenantEnabled: vi.fn(),
  changeMemberEnabled: vi.fn(),
  changeMemberRole: vi.fn(),
}));

const TENANT: TenantView = {
  id: "t-1",
  tenantKey: "kongming_prod",
  name: "孔明生产",
  status: "ACTIVE",
  updatedAt: "2026-12-18T00:00:00Z",
  members: [],
};

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(fetchTenants).mockResolvedValue([TENANT]);
});

describe("TenantsPage", () => {
  it("配置了服务管理台地址时按租户 Key 生成跳转链接", async () => {
    vi.mocked(fetchConsoleConfig).mockResolvedValue({
      serviceConsoleUrl: "https://km.example.internal/admin",
    });
    renderWithQuery(<TenantsPage />);

    const link = await screen.findByRole("link", { name: "服务管理台" });
    expect(link).toHaveAttribute(
      "href",
      "https://km.example.internal/admin?tenant=kongming_prod",
    );
    expect(link).toHaveAttribute("target", "_blank");
  });

  it("未配置服务管理台地址时安静隐藏入口", async () => {
    vi.mocked(fetchConsoleConfig).mockResolvedValue({ serviceConsoleUrl: "" });
    renderWithQuery(<TenantsPage />);

    await screen.findByText("孔明生产");
    expect(screen.queryByRole("link", { name: "服务管理台" })).not.toBeInTheDocument();
  });
});
