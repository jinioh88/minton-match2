import { expect, test } from "@playwright/test";
import { expectPath } from "./helpers";

test("비회원은 찾기를 볼 수 있고 나머지 탭에서는 로그인을 안내받는다", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "모임 찾기" })).toBeVisible();
  await expect(page.getByRole("link", { name: "찾기", exact: true })).toHaveAttribute("aria-current", "page");

  for (const [name, path] of [
    ["내 모임", "/my-meetups"],
    ["채팅", "/chat"],
    ["내 정보", "/me"],
  ]) {
    await page.getByRole("navigation").getByRole("link", { name }).click();
    await expectPath(page, path);
    await expect(page.getByRole("heading", { name: "가입하면 쓸 수 있어요" })).toBeVisible();
  }

  await page.getByRole("link", { name: "가입하고 시작하기" }).click();
  await expectPath(page, "/login?from=%2Fme");
});

test("비회원이 프로필 화면을 바로 열면 로그인이나 안내로 보낸다", async ({ page }) => {
  await page.goto("/signup/profile?from=/chat");
  await expectPath(page, "/login?from=%2Fchat");
  await page.goto("/me/edit");
  await expectPath(page, "/me");
});

test("너비 320에서 넘치지 않고 PC에서는 가운데에 480 너비로 보인다", async ({ page }) => {
  for (const path of ["/", "/meetups/new", "/me", "/login", "/signup/terms"]) {
    await page.setViewportSize({ width: 320, height: 640 });
    await page.goto(path);
    await expect(page.getByRole("heading").first()).toBeVisible();
    // 모바일 Chromium은 내용이 넘치면 innerWidth도 늘어나므로 정한 너비와 비교한다.
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(width, path).toBeLessThanOrEqual(320);
  }

  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto("/");
  const box = (await page.locator("main").boundingBox())!;
  expect(box.width).toBeLessThanOrEqual(480);
  expect(box.x + box.width / 2).toBeCloseTo(640, 0);
});
