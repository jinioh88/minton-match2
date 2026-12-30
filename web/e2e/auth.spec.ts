import { expect, test } from "@playwright/test";
import {
  agreeToTerms,
  expectPath,
  expireAccessToken,
  loginWithKakao,
  newMember,
  signUp,
} from "./helpers";

test("카카오에서 취소하면 오류 없이 로그인 화면으로 온다", async ({ page }) => {
  await page.goto("/login?from=/chat");
  await page.getByRole("link", { name: "카카오 로그인" }).click();
  await page.getByRole("button", { name: "취소" }).click();

  await expectPath(page, "/login?from=%2Fchat");
  await expect(page.getByRole("link", { name: "카카오 로그인" })).toBeVisible();
  await expect(page.getByText("로그인을 마치지 못했어요")).toHaveCount(0);
});

test("우리가 시작하지 않은 로그인은 받지 않는다", async ({ page, context }) => {
  await page.goto("/api/auth/kakao/callback?code=stolen&state=forged");

  await expect(page.getByText("카카오 로그인을 마치지 못했어요")).toBeVisible();
  expect(await context.cookies()).toEqual([]);
});

test("돌아갈 주소에 다른 사이트를 넣어도 이동하지 않는다", async ({ page }) => {
  await signUp(page);
  await page.goto("/login?from=//evil.example");
  await expectPath(page, "/");
});

test("약관은 두 가지를 확인해야 넘어가고, 가입 시간이 지나면 로그인으로 돌아간다", async ({
  page,
  context,
}) => {
  await page.goto("/login?from=/chat");
  await loginWithKakao(page, newMember().id);
  await expectPath(page, "/signup/terms?from=%2Fchat");

  await page.getByLabel("만 14세 이상이에요").check();
  // 막힌 버튼이라 눌러도 넘어가지 않는다.
  await page.getByRole("button", { name: "다음" }).click({ force: true });
  await expect(page.getByText("모두 확인하면 다음으로 갈 수 있어요")).toBeVisible();
  await expectPath(page, "/signup/terms?from=%2Fchat");

  // 문서는 새 탭에서 열리고, 돌아오면 체크한 내용이 남아 있다.
  for (const title of ["이용약관", "개인정보 처리방침"]) {
    const opened = page.waitForEvent("popup");
    await page.getByRole("link", { name: `${title} 보기` }).click();
    const document = await opened;
    await expect(document.getByRole("heading", { name: title, level: 1 })).toBeVisible();
    await document.close();
  }
  await expect(page.getByLabel("만 14세 이상이에요")).toBeChecked();
  await expect(page.getByLabel("이용약관에 동의해요")).not.toBeChecked();

  await context.clearCookies({ name: "signup_token" });
  await agreeToTerms(page);
  await expect(page.getByRole("dialog")).toContainText("가입 시간이 지났어요");
  await page.getByRole("button", { name: "로그인으로 돌아가기" }).click();
  await expectPath(page, "/login?from=%2Fchat");
});

test("토큰은 화면의 스크립트가 읽을 수 없다", async ({ page, context }) => {
  await signUp(page);

  expect(await page.evaluate(() => document.cookie)).toBe("");
  const cookies = await context.cookies();
  expect(cookies.map(({ name }) => name).toSorted()).toEqual(["access_token", "refresh_token"]);
  expect(cookies.every(({ httpOnly }) => httpOnly)).toBe(true);
  const stored = await page.evaluate(() => JSON.stringify({ ...localStorage, ...sessionStorage }));
  expect(JSON.parse(stored)).toEqual({ lastLoginProvider: "KAKAO" });
});

test("탭 두 개에서 함께 만료돼도 한 번만 갱신하고 모두 성공한다", async ({ page, context }) => {
  const { nickname } = await signUp(page);
  const other = await context.newPage();
  await other.goto("/me");
  await expect(other.getByRole("heading", { name: nickname })).toBeVisible();

  let refreshes = 0;
  context.on("request", (request) => {
    if (request.url().endsWith("/api/auth/refresh")) refreshes += 1;
  });
  for (let round = 1; round <= 3; round += 1) {
    await expireAccessToken(context);
    await Promise.all([page.reload(), other.reload()]);
    await expect(page.getByRole("heading", { name: nickname })).toBeVisible();
    await expect(other.getByRole("heading", { name: nickname })).toBeVisible();
    expect(refreshes).toBe(round);
  }
});

test("갱신 토큰이 쓸 수 없게 되면 비회원이 된다", async ({ page, context }) => {
  await signUp(page);
  const [refresh] = (await context.cookies()).filter(({ name }) => name === "refresh_token");
  await expireAccessToken(context);
  await context.addCookies([{ ...refresh, value: "00000000-0000-0000-0000-000000000000" }]);

  await page.reload();

  await expect(page.getByRole("heading", { name: "가입하면 쓸 수 있어요" })).toBeVisible();
  expect(await context.cookies()).toEqual([]);
});

test("연결 오류로는 로그아웃되지 않고 다시 시도할 수 있다", async ({ page }) => {
  const { nickname } = await signUp(page);
  await page.route("**/api/members/me", (route) => route.abort());
  await page.reload();
  await expect(page.getByText("인터넷 연결을 확인하고 다시 시도해 주세요")).toBeVisible();

  await page.unroute("**/api/members/me");
  await page.getByRole("button", { name: "다시 불러오기" }).click();
  await expect(page.getByRole("heading", { name: nickname })).toBeVisible();
});

test("다른 사이트의 변경 요청은 403이다", async ({ request }) => {
  const response = await request.post("/api/auth/logout", {
    headers: { origin: "https://evil.example" },
  });
  expect(response.status()).toBe(403);
});
