import { expect, test } from "@playwright/test";

const token =
  "eyJhbGciOiJub25lIn0.eyJzdWIiOiJzdWItZTJlIiwidXNlcm5hbWUiOiJlMmUiLCJyb2xlIjoiQURNSU4ifQ.sig";

type TenantMember = {
  subject: string;
  role: string;
  status: string;
};

type Tenant = {
  id: string;
  tenantKey: string;
  name: string;
  status: string;
  updatedAt: string;
  members: TenantMember[];
};

test("管理员可创建租户并添加成员", async ({ page }) => {
  const tenants: Tenant[] = [];
  let createBody: unknown;
  let memberBody: unknown;

  await page.route("**/auth/refresh", (route) => route.fulfill({ status: 200, json: { token } }));
  await page.route("**/admin/tenants**", async (route) => {
    const request = route.request();
    const pathname = new URL(request.url()).pathname;

    if (request.method() === "GET" && pathname === "/admin/tenants") {
      await route.fulfill({ status: 200, json: tenants });
      return;
    }

    if (request.method() === "POST" && pathname === "/admin/tenants") {
      createBody = request.postDataJSON();
      const tenant: Tenant = {
        id: "tenant-e2e",
        tenantKey: "tenant-e2e",
        name: "端到端租户",
        status: "ACTIVE",
        updatedAt: "2026-12-17T00:00:00Z",
        members: [],
      };
      tenants.push(tenant);
      await route.fulfill({ status: 200, json: tenant });
      return;
    }

    if (request.method() === "POST" && pathname === "/admin/tenants/tenant-e2e/members") {
      memberBody = request.postDataJSON();
      const tenant = tenants.find(({ id }) => id === "tenant-e2e");
      if (!tenant) {
        await route.fulfill({ status: 404, json: { detail: "租户不存在" } });
        return;
      }
      tenant.members.push({
        subject: "sub-e2e-member",
        role: "MEMBER",
        status: "ACTIVE",
      });
      await route.fulfill({ status: 200, json: tenant });
      return;
    }

    await route.fulfill({ status: 404, json: { detail: "未匹配的测试请求" } });
  });

  await page.goto("/tenants");
  await expect(page.getByRole("heading", { name: "租户与成员" })).toBeVisible();
  await page.getByRole("button", { name: "新建租户" }).click();
  await page.getByLabel("tenant_key").fill("tenant-e2e");
  await page.getByLabel("名称").fill("端到端租户");
  await page.getByLabel("原因（必填）").fill("验证租户目录页面");
  await page.getByRole("button", { name: "创建", exact: true }).click();

  await expect(page.getByText("端到端租户")).toBeVisible();
  expect(createBody).toEqual({
    tenantKey: "tenant-e2e",
    name: "端到端租户",
    reason: "验证租户目录页面",
  });

  await page.getByRole("button", { name: "成员", exact: true }).click();
  await page.getByPlaceholder("Keycloak subject").fill("sub-e2e-member");
  await page.getByPlaceholder("变更原因（必填）").fill("验证成员添加");
  await page.getByRole("button", { name: "添加成员" }).click();

  await expect(page.getByText("成员已加入")).toBeVisible();
  await expect(page.getByText("sub-e2e-member", { exact: true })).toBeVisible();
  expect(memberBody).toEqual({
    subject: "sub-e2e-member",
    role: "MEMBER",
    reason: "验证成员添加",
  });
});
