import { expect, test } from "@playwright/test";

const token =
  "eyJhbGciOiJub25lIn0.eyJzdWIiOiJzdWItZTJlIiwidXNlcm5hbWUiOiJlMmUiLCJyb2xlIjoiVVNFUiJ9.sig";

test("移动端表单控件满足44px触控高度", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 900 });
  await page.route("**/auth/refresh", (route) => route.fulfill({ status: 200, json: { token } }));
  await page.route("**/payments/orders**", (route) => route.fulfill({ status: 200, json: [] }));
  await page.goto("/payments");

  const amount = page.getByLabel("金额(元)");
  await expect(amount).toBeVisible();
  expect((await amount.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(44);

  await page.setViewportSize({ width: 1280, height: 900 });
  expect((await amount.boundingBox())?.height ?? 0).toBe(36);
});

test("列表在三档宽度与亮暗主题下保持适配", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 900 });
  await page.addInitScript(() => localStorage.setItem("jinguan-theme", "light"));
  await page.route("**/auth/refresh", (route) => route.fulfill({ status: 200, json: { token } }));
  await page.route("**/payments/orders**", (route) =>
    route.fulfill({
      status: 200,
      json: [
        {
          orderId: "ord-responsive",
          subject: "sub-e2e",
          amountCredits: "1230000000",
          currency: "CNY",
          status: "CREATED",
          createdAt: "2026-12-17T00:00:00Z",
          paidAt: null,
          expiresAt: "2026-12-17T01:00:00Z",
        },
      ],
    }),
  );

  await page.goto("/payments");
  const table = page.locator('[data-slot="table"]');
  const cards = page.locator('[data-slot="data-list-cards"]');
  const paymentCard = page.locator('[data-slot="data-list-cards"] [data-row-key="ord-responsive"]');
  // 卡片视觉面在 MobileCard 根节点(行包裹层只承载 data-row-key),取色读直接子级。
  const cardSurface = paymentCard.locator("> div").first();
  await expect(paymentCard).toBeVisible();
  const amountCardValue = paymentCard
    .locator("dl > div")
    .filter({ has: page.getByText("金额(元)", { exact: true }) })
    .locator("dd");
  await expect(amountCardValue).toHaveCSS("text-align", "left");
  const lightCardColor = await cardSurface.evaluate(
    (element) => getComputedStyle(element).backgroundColor,
  );

  for (const width of [375, 768, 1280]) {
    await page.setViewportSize({ width, height: 900 });
    if (width < 768) {
      await expect(cards).toBeVisible();
      await expect(table).toBeHidden();
    } else {
      await expect(table).toBeVisible();
      await expect(cards).toBeHidden();
      await expect(table.locator("tbody tr").first().locator("td").nth(1)).toHaveCSS(
        "text-align",
        "right",
      );
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      width,
    );
  }

  await page.setViewportSize({ width: 375, height: 900 });
  await page.getByRole("button", { name: "切换深浅主题" }).first().click();
  await expect(page.locator("html")).toHaveClass(/\bdark\b/);
  const darkCardColor = await cardSurface.evaluate(
    (element) => getComputedStyle(element).backgroundColor,
  );
  expect(darkCardColor).not.toBe(lightCardColor);

  for (const width of [375, 768, 1280]) {
    await page.setViewportSize({ width, height: 900 });
    if (width < 768) {
      await expect(cards).toBeVisible();
      await expect(table).toBeHidden();
    } else {
      await expect(table).toBeVisible();
      await expect(cards).toBeHidden();
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      width,
    );
  }
});
