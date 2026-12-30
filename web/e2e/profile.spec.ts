import { expect, test } from "@playwright/test";
import {
  agreeToTerms,
  expectPath,
  fillProfile,
  loginWithKakao,
  newMember,
  signUp,
} from "./helpers";

test("가입하고, 고치고, 로그아웃하고, 다시 로그인하면 같은 회원이다", async ({ page, context }) => {
  const member = newMember();

  // 가입: 채팅 탭에서 시작해 도중에 새로 고쳐도 채팅으로 돌아온다.
  await page.goto("/chat");
  await page.getByRole("link", { name: "가입하고 시작하기" }).click();
  await loginWithKakao(page, member.id);
  await page.reload();
  await agreeToTerms(page);
  await expectPath(page, "/signup/profile?from=%2Fchat");
  await page.reload();
  await fillProfile(page, member.nickname);
  await expectPath(page, "/chat");
  await expect(page.getByText("준비하고 있어요")).toBeVisible();
  await expect(page.getByText("가입을 마쳤어요").first()).toBeVisible();

  // 내 정보
  await page.getByRole("link", { name: "내 정보" }).click();
  await expect(page.getByRole("heading", { name: member.nickname })).toBeVisible();
  for (const text of ["C (자가 신고)", "여성", "은평구"]) {
    await expect(page.getByText(text, { exact: true })).toBeVisible();
  }

  // 수정: 바꾼 항목만 보낸다.
  await page.getByRole("link", { name: "프로필 더 채우기" }).click();
  await page.getByRole("button", { name: "저장하기" }).click({ force: true });
  await expect(page.getByText("바뀐 내용이 없어요")).toBeVisible();
  await page.getByRole("button", { name: /^급수/ }).click();
  await page.getByRole("dialog").getByRole("button", { name: /^B / }).click();
  await page.getByLabel("구력 (년)").fill("2");
  await page.getByLabel("소개").fill("주말에 쳐요");
  await page.getByRole("button", { name: "저장하기" }).click();
  await expect(page.getByText("선택 정보를 저장하려면 동의해 주세요")).toBeVisible();

  await page.getByLabel("선택 정보를 저장하는 데 동의해요").check();
  const [sent] = await Promise.all([
    page.waitForRequest((request) => request.method() === "PATCH"),
    page.getByRole("button", { name: "저장하기" }).click(),
  ]);
  expect(sent.postDataJSON()).toEqual({
    skillLevel: "B",
    careerMonths: 24,
    introduction: "주말에 쳐요",
    optionalInfoConsent: { version: "2026-12-01" },
  });
  await expectPath(page, "/me");
  for (const text of ["B (자가 신고)", "2년", "주말에 쳐요"]) {
    await expect(page.getByText(text, { exact: true })).toBeVisible();
  }

  // 선택 항목을 비우면 지워지고, 동의는 다시 묻지 않는다.
  await page.getByRole("link", { name: "프로필 더 채우기" }).click();
  await expect(page.getByLabel("소개")).toHaveValue("주말에 쳐요");
  await expect(page.getByLabel("선택 정보를 저장하는 데 동의해요")).toHaveCount(0);
  await page.getByLabel("소개").fill("");
  await page.getByRole("button", { name: "저장하기" }).click();
  await expectPath(page, "/me");
  await page.reload();
  await expect(page.getByText("2년", { exact: true })).toBeVisible();
  await expect(page.getByText("주말에 쳐요")).toHaveCount(0);

  // 로그아웃하면 다른 탭도 다음 요청부터 비회원이다.
  const other = await context.newPage();
  await other.goto("/me/edit");
  await expect(other.getByLabel("닉네임")).toHaveValue(member.nickname);
  await page.getByRole("button", { name: "로그아웃", exact: true }).click();
  await expect(page.getByRole("dialog")).toContainText("다른 기기에서도 30분 안에 로그아웃돼요");
  await page.getByRole("button", { name: "로그아웃하기" }).click();
  await expect(page.getByRole("heading", { name: "가입하면 쓸 수 있어요" })).toBeVisible();
  expect(await context.cookies()).toEqual([]);
  await other.getByRole("button", { name: "남성" }).click();
  await other.getByRole("button", { name: "저장하기" }).click();
  await expectPath(other, "/me");
  await expect(other.getByRole("heading", { name: "가입하면 쓸 수 있어요" })).toBeVisible();
  await other.close();

  // 다시 로그인: 약관 없이 같은 프로필이 나온다.
  await page.getByRole("link", { name: "가입하고 시작하기" }).click();
  await expect(page.getByText("마지막에 카카오로 로그인했어요")).toBeVisible();
  await loginWithKakao(page, member.id);
  await expectPath(page, "/me");
  await expect(page.getByRole("heading", { name: member.nickname })).toBeVisible();
  await expect(page.getByText("B (자가 신고)")).toBeVisible();
});

test("프로필 입력은 필수 항목을 확인하고 뒤로 가면 앞 단계로 간다", async ({ page }) => {
  const taken = await signUp(page);
  await page.context().clearCookies();

  await page.goto("/login?from=/chat");
  await loginWithKakao(page, newMember().id);
  await agreeToTerms(page);

  const next = page.getByRole("button", { name: "다음" });
  await next.click();
  await expect(page.getByText("닉네임을 적어 주세요")).toBeVisible();
  await expect(page.getByText("성별을 골라 주세요")).toBeVisible();

  await page.getByRole("button", { name: "남성" }).click();
  await page.getByLabel("닉네임").fill(taken.nickname);
  await expect(page.getByText("이미 쓰는 닉네임이에요")).toBeVisible();
  const { nickname } = newMember();
  await page.getByLabel("닉네임").fill(nickname);
  await expect(page.getByText("쓸 수 있는 닉네임이에요")).toBeVisible();
  await next.click();

  await expect(page.getByRole("heading", { name: "급수를 골라 주세요" })).toBeVisible();
  await expect(page.getByRole("main").getByRole("listitem")).toHaveCount(6);
  await next.click();
  await expect(page.getByRole("alert").filter({ hasText: "급수를" })).toBeVisible();
  await page.getByRole("button", { name: /^S / }).click();
  await next.click();
  await expect(page.getByRole("heading", { name: "주로 어디서 치나요?" })).toBeVisible();

  // 브라우저의 뒤로 가기는 단계를 하나씩 되돌리고 입력은 남긴다.
  await page.goBack();
  await expect(page.getByRole("button", { name: /^S /, pressed: true })).toBeVisible();
  await page.goBack();
  await expect(page.getByLabel("닉네임")).toHaveValue(nickname);
  await next.click();
  await next.click();

  await page.getByRole("button", { name: "가입 마치기" }).click();
  await expect(page.getByText("동네를 한 곳 이상 골라 주세요")).toBeVisible();
  for (const name of ["강남구", "은평구", "덕양구", "마포구"]) {
    await page.getByRole("button", { name, exact: true }).click();
  }
  await expect(page.getByText("3곳을 모두 골랐어요")).toBeVisible();
  await expect(page.getByRole("button", { name: "마포구", pressed: false })).toBeVisible();

  // 저장할 때 닉네임이 선점되면 1단계에서 이유를 보여주고 입력은 남긴다.
  await page.route(
    "**/api/members/me/profile",
    (route) =>
      route.fulfill({
        status: 409,
        json: { code: "NICKNAME_DUPLICATED", message: "이미 쓰는 닉네임이에요" },
      }),
    { times: 1 },
  );
  await page.getByRole("button", { name: "가입 마치기" }).click();
  await expect(page.getByText("이미 쓰는 닉네임이에요")).toBeVisible();
  await expect(page.getByLabel("닉네임")).toHaveValue(nickname);
  const other = newMember().nickname;
  await page.getByLabel("닉네임").fill(other);
  await next.click();
  await next.click();

  // 서버 오류가 나도 입력이 남는다.
  await page.route("**/api/members/me/profile", (route) => route.abort(), { times: 1 });
  await page.getByRole("button", { name: "가입 마치기" }).click();
  await expect(page.getByText("인터넷 연결을 확인하고 다시 시도해 주세요")).toBeVisible();
  await expect(page.getByRole("button", { name: "덕양구", pressed: true })).toBeVisible();
  await page.getByRole("button", { name: "가입 마치기" }).click();
  await expectPath(page, "/chat");
});

test("프로필 입력을 그만둬도 다음에 이어서 한다", async ({ page }) => {
  const { id, nickname } = newMember();
  await page.goto("/login");
  await loginWithKakao(page, id);
  await agreeToTerms(page);
  await expect(page.getByLabel("닉네임")).toBeVisible();

  await page.goto("/me");
  await expect(page.getByRole("heading", { name: "프로필을 마저 입력해 주세요" })).toBeVisible();
  await page.context().clearCookies();

  await page.goto("/login?from=/me");
  await loginWithKakao(page, id);
  await expectPath(page, "/signup/profile?from=%2Fme");
  await fillProfile(page, nickname);
  await expectPath(page, "/me");
});

test("저장하지 않고 나가면 확인한다", async ({ page }) => {
  await signUp(page);
  await page.getByRole("link", { name: "프로필 더 채우기" }).click();
  const introduction = page.getByLabel("소개");
  const sheet = page.getByRole("dialog");
  await introduction.fill("고치는 중");

  // 브라우저의 뒤로 가기
  await page.goBack();
  await expect(sheet).toContainText("저장하지 않고 나갈까요?");
  await page.getByRole("button", { name: "그대로 두기" }).click();
  await expect(sheet).toBeHidden();
  await expect(introduction).toHaveValue("고치는 중");

  // 창이 열려 있을 때 뒤로 가면 창만 닫힌다.
  await page.getByRole("button", { name: /^선호 동네/ }).click();
  await expect(sheet).toBeVisible();
  await page.goBack();
  await expect(sheet).toBeHidden();
  await expect(introduction).toHaveValue("고치는 중");

  // 화면의 뒤로 버튼
  await page.getByRole("button", { name: "뒤로" }).click();
  await page.getByRole("button", { name: "나가기" }).click();
  await expectPath(page, "/me");
  await expect(page.getByText("고치는 중")).toHaveCount(0);
});

test("창은 키보드로 닫을 수 있고 원래 자리로 초점이 돌아온다", async ({ page }) => {
  await signUp(page);
  await page.getByRole("link", { name: "프로필 더 채우기" }).click();
  const areas = page.getByRole("button", { name: /^선호 동네/ });
  await areas.focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("dialog")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog")).toBeHidden();
  await expect(areas).toBeFocused();
});

test("누르는 영역은 44 이상이고, 너비 320에서 넘치지 않고, 토스트가 버튼을 가리지 않는다", async ({
  page,
}) => {
  await page.setViewportSize({ width: 320, height: 640 });
  await signUp(page);
  await expect(page.locator("[aria-hidden] > p")).toBeVisible();
  const toast = (await page.locator("[aria-hidden] > p").boundingBox())!;
  const tabs = (await page.getByRole("navigation").boundingBox())!;
  expect(toast.y + toast.height).toBeLessThanOrEqual(tabs.y);

  for (const path of ["/me", "/me/edit"]) {
    await page.goto(path);
    await expect(page.getByRole("button").first()).toBeVisible();
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(width, path).toBeLessThanOrEqual(320);
    for (const target of await page.locator("button, a, label:has(input)").all()) {
      const box = (await target.boundingBox())!;
      const name = await target.innerText();
      expect(Math.min(box.width, box.height), name).toBeGreaterThanOrEqual(44);
    }
  }
});
