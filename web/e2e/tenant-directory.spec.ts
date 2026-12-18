import { expect, test } from "@playwright/test";

const token =
  "eyJhbGciOiJub25lIn0.eyJzdWIiOiJhZG1pbi1lMmUiLCJ1c2VybmFtZSI6ImFkbWluLWUyZSIsInJvbGUiOiJBRE1JTiJ9.sig";

test("租户目录支持改名、成员管理并跳转团队与部门管理", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 900 });
  await page.route("**/auth/refresh", (route) => route.fulfill({ status: 200, json: { token } }));

  let tenant = {
    id: "tenant-e2e",
    tenantKey: "tenant-e2e",
    name: "练习租户",
    status: "ACTIVE",
    updatedAt: "2026-12-17T00:00:00Z",
    members: [{ subject: "owner-e2e", role: "OWNER", status: "ACTIVE" }],
  };

  await page.route("**/admin/tenants**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());

    if (request.method() === "GET" && url.pathname === "/admin/tenants") {
      await route.fulfill({ status: 200, json: [tenant] });
      return;
    }

    if (request.method() === "PATCH" && url.pathname === "/admin/tenants/tenant-e2e") {
      const body = request.postDataJSON() as { name: string };
      tenant = { ...tenant, name: body.name };
      await route.fulfill({ status: 200, json: tenant });
      return;
    }

    if (
      request.method() === "POST" &&
      url.pathname === "/admin/tenants/tenant-e2e/members"
    ) {
      const body = request.postDataJSON() as { subject: string; role: string };
      tenant = {
        ...tenant,
        members: [...tenant.members, { ...body, status: "ACTIVE" }],
      };
      await route.fulfill({ status: 200, json: tenant });
      return;
    }

    await route.continue();
  });

  await page.goto("/tenants");
  await expect(page.getByText("练习租户", { exact: true })).toBeVisible();

  // 管理台跳转链接在打开弹层前断言:成员 FormSheet 添加成功后不关闭(Radix 模态
  // 将背景标 aria-hidden),此时角色查询找不到 PageHeader 里的链接。
  const teamLink = page.getByRole("link", { name: "团队管理" });
  const deptLink = page.getByRole("link", { name: "部门管理" });
  await expect(teamLink).toHaveAttribute("href", "http://localhost:5174/teams");
  await expect(deptLink).toHaveAttribute("href", "http://localhost:5174/depts");
  await expect(teamLink).toHaveAttribute("target", "_blank");
  await expect(deptLink).toHaveAttribute("target", "_blank");

  await page.getByRole("button", { name: "编辑租户" }).click();
  await page.getByLabel("名称").fill("新名称");
  await page.getByLabel("原因（必填）").fill("信息修正");
  await page.getByRole("button", { name: "保存" }).click();
  await expect(page.getByText("新名称", { exact: true })).toBeVisible();

  await page.getByRole("button", { name: "成员" }).click();
  await expect(page.getByText("owner-e2e", { exact: true })).toBeVisible();
  await page.getByPlaceholder("Keycloak subject").fill("member-e2e");
  await page.getByPlaceholder("变更原因（必填）").fill("加入练习");
  await page.getByRole("button", { name: "添加成员" }).click();
  await expect(page.getByText("member-e2e", { exact: true })).toBeVisible();
});
