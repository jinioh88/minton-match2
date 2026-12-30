import { expect, test } from "@playwright/test";
import { expectPath } from "./helpers";

test("약관과 처리방침은 로그인 없이 열리고 서로 이어진다", async ({ page }) => {
  await page.goto("/terms");
  await expect(page.getByRole("heading", { name: "이용약관", level: 1 })).toBeVisible();
  await expect(page.getByRole("heading", { name: "제1조 (목적)" })).toBeVisible();
  await page.getByRole("link", { name: "개인정보 처리방침" }).click();
  await expectPath(page, "/privacy");
  await expect(page.getByRole("table").first()).toBeVisible();
});

test("너비 320에서 화면은 넘치지 않고 넓은 표만 옆으로 밀린다", async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  for (const path of ["/terms", "/privacy"]) {
    await page.goto(path);
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(width, path).toBeLessThanOrEqual(320);
  }
  const overflows = await page
    .getByRole("region")
    .evaluateAll((regions) => regions.map((region) => region.scrollWidth > region.clientWidth));
  expect(overflows).toContain(true);
});
