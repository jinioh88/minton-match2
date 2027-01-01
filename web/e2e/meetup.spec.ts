import { randomInt } from "node:crypto";
import { expect, type Page, test } from "@playwright/test";
import { agreeToTerms, expectPath, fillProfile, logIn, loginWithKakao, newMember, signUp } from "./helpers";
import { at, change, dateLabel, newHost } from "./meetups";

const sheet = (page: Page) => page.getByRole("dialog");
const button = (page: Page, name: string | RegExp) =>
  page.getByRole("button", { name, exact: typeof name === "string" });
/** 화면의 오류. Next.js가 화면 이름을 읽어 주는 alert는 뺀다. */
const alert = (page: Page) => page.locator("p[role=alert]");
/** 카드 하나. 장소 이름은 테스트마다 다르다. */
const card = (page: Page, place: string) => page.getByRole("link", { name: place });
/** 글이 쌓인 DB에서는 첫 쪽에 없을 수 있어 나올 때까지 내린다. */
const scrollToCard = (page: Page, place: string) =>
  expect(async () => {
    await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight));
    await expect(card(page, place)).toBeVisible({ timeout: 300 });
  }).toPass({ intervals: [100] });
const newPlace = () => `체육관${newMember().id}`;

const koreaMonth = () => new Date(Date.now() + 9 * 60 * 60 * 1000).toISOString().slice(0, 7);
function nextMonth(month: string): string {
  const [year, number] = month.split("-").map(Number);
  return new Date(Date.UTC(year, number)).toISOString().slice(0, 7);
}

/** 다음 달 1일 저녁의 모임을 적는다. */
async function fillSchedule(page: Page, place: string, { start = "19:00", area = "" } = {}) {
  await button(page, /^날짜 /).click();
  await sheet(page).getByRole("button", { name: "다음 달" }).click();
  await sheet(page).getByRole("button", { name: /월 1일 / }).click();
  await button(page, /^시작 /).click();
  await sheet(page).getByRole("button", { name: start, exact: true }).click();
  if (area) {
    await button(page, /^지역 /).click();
    await sheet(page).getByRole("button", { name: area, exact: true }).click();
  }
  await page.getByLabel("체육관과 코트").fill(place);
}

async function pickLevel(page: Page, which: "높은 급수" | "낮은 급수", level: string, slot = 0) {
  await button(page, new RegExp(`^${which} `)).nth(slot).click();
  await sheet(page).getByRole("button", { name: level, exact: true }).click();
}

test("비회원이 모임 열기 → 가입 → 올리기, 다른 회원이 찾아서 본다", async ({ page, browser }) => {
  const place = newPlace();
  const host = newMember();
  await page.goto("/");
  await page.getByRole("link", { name: "모임 열기" }).first().click();
  await expectPath(page, "/login?from=%2Fmeetups%2Fnew");
  await loginWithKakao(page, host.id);
  await agreeToTerms(page);
  await fillProfile(page, host.nickname);
  await expectPath(page, "/meetups/new");

  await fillSchedule(page, place);
  await expect(button(page, "종료 22:00")).toBeVisible();
  await button(page, "다음").click();
  await pickLevel(page, "높은 급수", "B");
  await pickLevel(page, "낮은 급수", "C");
  await page.getByRole("button", { name: "1번째 구간 인원 늘리기" }).click();
  await page.getByRole("button", { name: "D 급수 늘리기" }).click();
  await button(page, "다음").click();
  await expect(
    page.getByText("누구나 볼 수 있고 검색에도 나와요. 연락처는 적지 마세요"),
  ).toBeVisible();
  const preview = await page.getByText(place).locator("..").innerText();
  await button(page, "모집 시작하기").click();

  await expect(page).toHaveURL(/\/m\/\d+$/);
  const path = new URL(page.url()).pathname;
  await expect(page.getByText("모임을 열었어요").first()).toBeVisible();
  await expect(button(page, "모임 관리")).toBeVisible();
  await expect(page.getByText("지금 모인 사람 2명")).toBeVisible();
  await expect(page.getByText("내 급수", { exact: true })).toHaveCount(0);

  // 올린 뒤의 카드가 미리보기와 같다.
  const find = `/?area=11380&date=${nextMonth(koreaMonth())}-01`;
  await page.goto(find);
  await scrollToCard(page, place);
  expect(await card(page, place).innerText()).toBe(preview);

  const other = await browser.newPage();
  await signUp(other);
  await other.goto(find);
  await scrollToCard(other, place);
  await expect(card(other, place)).toContainText("내 급수 자리");
  await card(other, place).click();
  await expectPath(other, path);
  await expect(other.getByText(`주최자 ${host.nickname}의 한마디`)).toBeVisible();
  await expect(other.getByRole("listitem")).toHaveText(["B~C 2명 모집 내 급수 2자리"]);
  await expect(other.getByRole("link", { name: "신청하기" })).toBeVisible();
  await other.close();

  const guest = await browser.newPage();
  await guest.goto(path);
  await expect(guest.getByRole("heading", { name: "주최자의 한마디" })).toBeVisible();
  await expect(guest.getByText(host.nickname)).toHaveCount(0);
  await guest.close();
});

test("가입을 거쳐 온 모임 열기에서 뒤로 가면 찾기가 나온다", async ({ page }) => {
  const { id } = await newHost();
  await page.goto("/");
  await page.getByRole("link", { name: "모임 열기" }).first().click();
  await loginWithKakao(page, id);
  await expectPath(page, "/meetups/new");
  await expect(page.getByRole("heading", { name: "언제, 어디서 치나요?" })).toBeVisible();
  await page.goBack();
  await expectPath(page, "/");
});

test("빠진 것을 알리고 뒤로 가기로 앞 단계로 가며, 적던 중에 나가면 확인한다", async ({ page }) => {
  await signUp(page);
  await page.goto("/");
  await page.getByRole("link", { name: "모임 열기" }).first().click();
  await button(page, "다음").click();
  await expect(alert(page)).toHaveText("날짜를 골라 주세요");
  await fillSchedule(page, newPlace());
  await button(page, "다음").click();

  await button(page, "다음").click();
  await expect(alert(page)).toHaveText("모집할 급수를 골라 주세요");
  await pickLevel(page, "높은 급수", "C");
  await button(page, "급수 구간 추가").click();
  await pickLevel(page, "높은 급수", "C", 1);
  await expect(alert(page)).toContainText("C 급수가 두 구간에 들어 있어요");

  await page.goBack();
  await expect(page.getByRole("heading", { name: "언제, 어디서 치나요?" })).toBeVisible();
  await page.goBack();
  await expect(sheet(page)).toContainText("모임 열기를 그만둘까요?");
  await button(page, "그대로 두기").click();
  await expect(button(page, "시작 19:00")).toBeVisible();
  await page.goBack();
  await button(page, "나가기").click();
  await expectPath(page, "/");
  await page.goto("/meetups/new");
  await expect(button(page, "시작 고르기")).toBeVisible();
});

test("새로 고치거나 로그인이 풀려도 적던 내용이 남고, 다른 회원에게는 나오지 않는다", async ({
  page,
  context,
}) => {
  const place = newPlace();
  const me = await signUp(page);
  const other = await newHost();
  await page.goto("/meetups/new");
  await fillSchedule(page, place);
  await button(page, "다음").click();
  await pickLevel(page, "높은 급수", "A");
  await page.reload();
  await expect(button(page, "높은 급수 A")).toBeVisible();

  await context.clearCookies();
  await page.reload();
  await page.getByRole("link", { name: "가입하고 시작하기" }).click();
  await loginWithKakao(page, me.id);
  await expect(button(page, "높은 급수 A")).toBeVisible();

  await context.clearCookies();
  await page.reload();
  await page.getByRole("link", { name: "가입하고 시작하기" }).click();
  await loginWithKakao(page, other.id);
  await expect(button(page, "시작 고르기")).toBeVisible();
  expect(await page.evaluate(() => JSON.stringify(sessionStorage))).not.toContain(place);
});

test("모임 열기로 돌아오지 않고 다른 화면으로 가면 적던 내용을 지운다", async ({
  page,
  context,
}) => {
  const place = newPlace();
  const host = await newHost();
  const saved = () => page.evaluate(() => JSON.stringify(sessionStorage));
  const write = async () => {
    await expect(page.getByLabel("체육관과 코트")).toHaveValue("");
    await page.getByLabel("체육관과 코트").fill(place);
    await expect.poll(saved).toContain(place);
  };
  await logIn(page, host.id, "/meetups/new");
  await write();
  await context.clearCookies();
  await page.reload();
  await page.getByRole("link", { name: "가입하고 시작하기" }).click();
  await expect(page.getByRole("link", { name: "카카오 로그인" })).toBeVisible();
  expect(await saved()).toContain(place);
  await page.goto("/");
  await expect.poll(saved).not.toContain(place);

  // 로그인한 채로 주소를 바꿔 나가도 같다.
  await logIn(page, host.id, "/meetups/new");
  await write();
  await page.goto("/my-meetups");
  await expect.poll(saved).not.toContain(place);
});

test("답을 받지 못하고 다시 눌러도 글은 하나이고, 같은 글이 있으면 그 글로 간다", async ({
  page,
}) => {
  const place = newPlace();
  await signUp(page);
  const write = async () => {
    await page.goto("/meetups/new");
    await fillSchedule(page, place);
    await button(page, "다음").click();
    await pickLevel(page, "높은 급수", "C");
    await button(page, "다음").click();
  };
  await write();
  // api에는 올라갔지만 답만 놓친다.
  await page.route("**/api/meetups", async (route) => {
    await route.fetch();
    await route.abort();
  });
  await button(page, "모집 시작하기").click();
  await expect(alert(page)).toContainText("인터넷 연결을 확인");
  await page.unroute("**/api/meetups");
  await button(page, "모집 시작하기").click();
  await expect(page).toHaveURL(/\/m\/\d+$/);
  const url = page.url();
  await expect(page.getByText("모임을 열었어요").first()).toBeVisible();

  await write();
  await button(page, "모집 시작하기").click();
  await expect(sheet(page)).toContainText("이미 연 모임이 있어요");
  await button(page, "모임 보기").click();
  await expect(page).toHaveURL(url);
});

test("서버가 거절하면 고칠 단계로 돌아가 이유를 보여준다", async ({ page }) => {
  await signUp(page);
  await page.goto("/meetups/new");
  await fillSchedule(page, newPlace());
  await button(page, "다음").click();
  await pickLevel(page, "높은 급수", "C");
  await button(page, "다음").click();
  const replies = [
    { status: 400, json: { code: "MEETUP_DATE_OUT_OF_RANGE", message: "날짜를 다시 골라 주세요" } },
    { status: 409, json: { code: "MEETUP_LIMIT_EXCEEDED", message: "모집 중인 글은 10개까지예요" } },
  ];
  await page.route("**/api/meetups", (route) => route.fulfill(replies.shift()!));
  await button(page, "모집 시작하기").click();
  await expect(page.getByRole("heading", { name: "언제, 어디서 치나요?" })).toBeVisible();
  await expect(alert(page)).toHaveText("날짜를 다시 골라 주세요");
  await expect(button(page, "시작 19:00")).toBeVisible();
  await button(page, "다음").click();
  await button(page, "다음").click();
  await button(page, "모집 시작하기").click();
  await expect(alert(page)).toHaveText("모집 중인 글은 10개까지예요");
});

test("상세는 이유를 보여주고, 불러오지 못하면 신청할 수 있는 것처럼 보이지 않는다", async ({
  page,
}) => {
  const host = await newHost();
  const noSlot = await host.open({
    slots: [{ minSkillLevel: "A", maxSkillLevel: "S", capacity: 1 }],
  });
  const men = await host.open({ startAt: at(8, 10), endAt: at(8, 13), genderCondition: "MALE_ONLY" });
  const canceled = await host.open({ startAt: at(9, 10), endAt: at(9, 13) });
  change(canceled, "status='CANCELED'");
  await signUp(page);

  await page.goto(`/m/${noSlot}`);
  await expect(button(page, "C 급수는 모집하지 않아요")).toBeVisible();
  await page.goto(`/m/${men}`);
  await expect(button(page, "남성만 신청할 수 있어요")).toBeVisible();
  await expect(page.getByText("성별 조건이 맞지 않아요")).toBeVisible();
  await page.goto(`/m/${canceled}`);
  await expect(page.getByRole("link", { name: "다른 모임 보기" })).toBeVisible();

  const api = `**/api/meetups/${noSlot}`;
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route(api, async (route) => {
    await held;
    await route.abort();
  });
  await page.goto(`/m/${noSlot}`);
  await expect(page.getByRole("progressbar", { name: "신청하기 처리 중" })).toBeVisible();
  const footer = page.locator("main + div");
  const height = (await footer.boundingBox())!.height;
  release();
  await expect(button(page, "다시 불러오기")).toBeVisible();
  await expect(page.getByRole("link", { name: "신청하기" })).toHaveCount(0);
  expect((await footer.boundingBox())!.height).toBe(height);
  await page.unroute(api);
  await button(page, "다시 불러오기").click();
  await expect(button(page, "C 급수는 모집하지 않아요")).toBeVisible();
  expect((await footer.boundingBox())!.height).toBe(height);
});

test("보는 중에 로그아웃하면 주최자가 사라진다", async ({ page, context }) => {
  const host = await newHost();
  const id = await host.open();
  await signUp(page);
  await page.goto(`/m/${id}`);
  await expect(page.getByText(`주최자 ${host.nickname}의 한마디`)).toBeVisible();
  await context.clearCookies();
  await page.evaluate(() => document.dispatchEvent(new Event("visibilitychange")));
  await expect(page.getByText(host.nickname)).toHaveCount(0);
  await expect(page.getByRole("heading", { name: "주최자의 한마디" })).toBeVisible();
});

test("이어서 불러오고, 상세에서 뒤로 오면 보던 자리와 조건이 그대로다", async ({ page }) => {
  // 다른 테스트가 쓰지 않는 동네를 번갈아 쓴다. 두 브라우저가 DB를 함께 쓰므로 장소로 세어 본다.
  const area = ["11740", "11110", "11140", "11170", "11200", "11215"][randomInt(6)];
  const prefix = newPlace();
  const hosts = await Promise.all([newHost(), newHost(), newHost()]);
  // 한꺼번에 올리면 api가 `SERVICE_BUSY`로 답할 수 있어 회원마다 차례로 올린다.
  await Promise.all(
    hosts.map(async (host, h) => {
      for (let i = 0; i < 9; i++) {
        await host.open({
          areaCode: area,
          placeName: `${prefix}-${h}${i}`,
          startAt: at(20 + i, 10),
          endAt: at(20 + i, 13),
        });
      }
    }),
  );
  await page.goto(`/?area=${area}`);
  const cards = page.getByRole("link", { name: prefix });
  await expect(async () => {
    await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight));
    expect(await cards.count()).toBe(27);
  }).toPass({ intervals: [100] });
  const names = await cards.allInnerTexts();
  expect(new Set(names).size).toBe(27);

  await cards.nth(20).scrollIntoViewIfNeeded();
  const before = await page.evaluate(() => window.scrollY);
  expect(before).toBeGreaterThan(1000);
  await cards.nth(20).click();
  await expect(page).toHaveURL(/\/m\/\d+$/);
  await expect(page.getByRole("heading", { name: "모집 글" })).toBeVisible();
  await page.goBack();
  await expectPath(page, `/?area=${area}`);
  await expect(cards).toHaveCount(27);
  await expect
    .poll(async () => Math.abs((await page.evaluate(() => window.scrollY)) - before))
    .toBeLessThan(5);
});

test("조건을 고르면 주소와 목록이 바뀌고, 글이 없으면 지울 수 있다", async ({ page }) => {
  const host = await newHost();
  const place = newPlace();
  const startAt = at(30, 10);
  await host.open({ areaCode: "11710", placeName: place, startAt, endAt: at(30, 13) });
  await page.goto("/?area=99999&date=2020-01-01&level=Z");
  await expect(button(page, "동네 선택")).toHaveAttribute("aria-pressed", "false");
  await expect(button(page, /내 급수/)).toHaveCount(0);

  await button(page, "동네 선택").click();
  await sheet(page).getByRole("button", { name: "송파구" }).click();
  await button(page, "모임 보기").click();
  await expectPath(page, "/?area=11710");
  await scrollToCard(page, place);
  await expect(card(page, place)).toContainText(dateLabel(startAt));

  await button(page, "날짜 선택").click();
  const day = startAt.slice(0, 10);
  const name = new RegExp(`^${Number(day.slice(5, 7))}월 ${Number(day.slice(8))}일 .요일, 모임 \\d+개`);
  for (let month = koreaMonth(); month < day.slice(0, 7); month = nextMonth(month)) {
    await sheet(page).getByRole("button", { name: "다음 달" }).click();
  }
  await sheet(page).getByRole("button", { name }).click();
  await expectPath(page, `/?area=11710&date=${day}`);
  await scrollToCard(page, place);
  await page.reload();
  await scrollToCard(page, place);

  await button(page, "조건").click();
  await sheet(page).getByRole("button", { name: "S", exact: true }).click();
  await button(page, "모임 보기").click();
  await expectPath(page, `/?area=11710&date=${day}&level=S`);
  await expect(page.getByRole("heading", { name: "조건에 맞는 모임이 아직 없어요" })).toBeVisible();
  await expect(button(page, "조건 1")).toBeVisible();
  await button(page, "조건 모두 지우기").click();
  await expectPath(page, "/");
});

test("내 급수만은 회원에게만 보이고 갈 수 있는 글만 나온다", async ({ page }) => {
  const host = await newHost();
  const [mine, others] = [newPlace(), newPlace()];
  const where = { areaCode: "11680", startAt: at(40, 10), endAt: at(40, 13) };
  await host.open({ ...where, placeName: mine });
  await host.open({
    ...where,
    placeName: others,
    slots: [{ minSkillLevel: "S", maxSkillLevel: "S", capacity: 1 }],
  });
  await signUp(page);
  await page.goto(`/?area=11680&date=${at(40, 10).slice(0, 10)}`);
  await scrollToCard(page, mine);
  await scrollToCard(page, others);
  await button(page, "내 급수(C)만").click();
  await scrollToCard(page, mine);
  await expect(card(page, others)).toHaveCount(0);
  await expect(page).toHaveURL(/mine=1/);
});

test("모임 열기의 모든 단계가 너비 320에서 넘치지 않는다", async ({ page }) => {
  await signUp(page);
  await page.setViewportSize({ width: 320, height: 640 });
  await page.goto("/meetups/new");
  const fits = async () =>
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320);
  await fillSchedule(page, "가".repeat(30), { start: "23:30", area: "덕양구" });
  await expect(button(page, "종료 다음 날 02:30")).toBeVisible();
  await fits();
  await button(page, /^날짜 /).click();
  await fits();
  await page.keyboard.press("Escape");
  await button(page, "다음").click();
  await pickLevel(page, "높은 급수", "초심");
  await button(page, "급수 구간 추가").click();
  await fits();
  await button(page, "삭제").last().click();
  await button(page, "다음").click();
  await expect(page.getByText("초보 환영")).toBeVisible();
  await fits();
});

test("프로필을 끝내지 않은 회원은 프로필을 마치고 모임 열기로 온다", async ({ page }) => {
  const { id, nickname } = newMember();
  await page.goto("/login");
  await loginWithKakao(page, id);
  await agreeToTerms(page);
  await expect(page.getByLabel("닉네임")).toBeVisible();
  await page.goto("/");
  await page.getByRole("link", { name: "모임 열기" }).first().click();
  await expectPath(page, "/signup/profile?from=%2Fmeetups%2Fnew");
  await fillProfile(page, nickname);
  await expectPath(page, "/meetups/new");
  await page.goBack();
  await expectPath(page, "/");
});

test("모임을 올리고 찾기로 돌아오면 목록에 새 글이 있다", async ({ page }) => {
  const place = newPlace();
  await signUp(page);
  const day = `${nextMonth(koreaMonth())}-01`;
  await page.goto(`/?area=11380&date=${day}&level=S`);
  await expect(page.getByRole("link", { name: "모임 열기" }).first()).toBeVisible();
  await page.getByRole("link", { name: "모임 열기" }).first().click();
  await fillSchedule(page, place);
  await button(page, "다음").click();
  await pickLevel(page, "높은 급수", "S");
  await button(page, "다음").click();
  await button(page, "모집 시작하기").click();
  await expect(page).toHaveURL(/\/m\/\d+$/);
  await page.goBack();
  await expectPath(page, `/?area=11380&date=${day}&level=S`);
  await scrollToCard(page, place);
});

test("찾기, 모임 열기, 상세에서 누르는 영역은 44 이상이고 너비 320에서 넘치지 않는다", async ({
  page,
}) => {
  const host = await newHost();
  const id = await host.open({
    areaCode: "11530",
    placeName: "가".repeat(30),
    reservedMembers: ["S", "A", "B", "C", "D", "BEGINNER"].map((skillLevel) => ({
      skillLevel,
      count: 5,
    })),
  });
  await signUp(page);
  await page.setViewportSize({ width: 320, height: 640 });
  const check = async (name: string) => {
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(width, name).toBeLessThanOrEqual(320);
    const small = await page.evaluate(() =>
      [...document.querySelectorAll<HTMLElement>("main a, main button, main + div *, dialog[open] button")]
        .filter((target) => target.matches("a, button") && target.checkVisibility())
        .map((target) => ({ text: target.innerText, box: target.getBoundingClientRect() }))
        // 그리면서 생기는 소수점 오차는 뺀다.
        .filter(({ box }) => Math.min(box.width, box.height) < 43.9)
        .map(({ text, box }) => `${text} ${box.width}x${box.height}`),
    );
    expect(small, name).toEqual([]);
  };
  await page.goto("/?area=11530");
  await expect(card(page, "가".repeat(30)).first()).toBeVisible();
  await check("찾기");
  for (const name of ["날짜 선택", "구로구", "조건"]) {
    await button(page, name).first().click();
    await expect(sheet(page)).toBeVisible();
    await check(`찾기의 ${name} 창`);
    await page.keyboard.press("Escape");
    await expect(sheet(page)).toBeHidden();
  }
  await page.goto(`/m/${id}`);
  await expect(page.getByRole("link", { name: "신청하기" })).toBeVisible();
  await check("상세");
  await page.goto("/meetups/new");
  await expect(button(page, "시작 고르기")).toBeVisible();
  await check("모임 열기");
});

test("로그인했는지 확인하는 동안 모임 열기를 눌러도 가입으로 이어진다", async ({ page }) => {
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route("**/api/members/me", async (route) => {
    await held;
    await route.continue();
  });
  await page.goto("/");
  const asked = page.waitForRequest("**/api/members/me").catch(() => null);
  await page.reload();
  expect(await asked).not.toBeNull();
  await page.getByRole("link", { name: "모임 열기" }).click();
  await expectPath(page, "/");
  release();
  await expectPath(page, "/login?from=%2Fmeetups%2Fnew");
});
