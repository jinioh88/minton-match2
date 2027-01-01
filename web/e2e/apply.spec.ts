import { type Browser, expect, type Page, test } from "@playwright/test";
import { agreeToTerms, expectPath, fillProfile, logIn, loginWithKakao, newMember } from "./helpers";
import { at, change, newHost } from "./meetups";

const sheet = (page: Page) => page.getByRole("dialog");
const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const link = (page: Page, name: string) => page.getByRole("link", { name, exact: true });
const heading = (page: Page, name: string) => page.getByRole("heading", { name, exact: true });
const message = (page: Page) => page.getByLabel("주최자에게 한마디 (선택)");
/** 화면의 오류. Next.js가 화면 이름을 읽어 주는 alert는 뺀다. */
const alert = (page: Page) => page.locator("p[role=alert]");
const newPlace = () => `체육관${newMember().id}`;
const guestOf = () => newHost({ skillLevel: "C" });
const dayOf = (instant: string) => instant.slice(0, 10);

/** 쿠키를 나누지 않는 다른 사람의 화면. */
async function another(browser: Browser, id: string, path: string) {
  const page = await (await browser.newContext()).newPage();
  await logIn(page, id, path);
  return page;
}

/** 다른 탭에 다녀온 것처럼 새로 읽게 한다. */
const comeBack = (page: Page) =>
  page.evaluate(() => document.dispatchEvent(new Event("visibilitychange")));

test("공유 링크에서 가입하고 신청 → 승인 → 내 모임 → 참가 취소 → 다시 신청 → 거절", async ({
  page,
  browser,
}) => {
  test.slow();
  const host = await newHost();
  const id = await host.open({ placeName: newPlace() });
  const detail = `/m/${id}`;
  const me = newMember();

  await page.goto(detail);
  await link(page, "신청하기").click();
  await expectPath(page, `/login?from=${encodeURIComponent(detail)}`);
  await loginWithKakao(page, me.id);
  await agreeToTerms(page);
  await fillProfile(page, me.nickname);
  await expectPath(page, detail);

  await link(page, "신청하기").click();
  await expect(page.getByText("B~C 자리에 신청해요")).toBeVisible();
  await message(page).fill("잘 부탁드려요");
  await button(page, "신청 보내기").click();
  await expectPath(page, detail);
  await expect(heading(page, "승인을 기다리고 있어요")).toBeVisible();
  await expect(page.getByText("신청을 보냈어요").first()).toBeVisible();
  // 신청만으로는 자리가 줄지 않는다.
  await expect(page.getByText("4자리")).toBeVisible();
  await page.goBack();
  expect(new URL(page.url()).pathname).not.toMatch(/apply|login|signup/);

  const manage = `${detail}/manage`;
  const owner = await another(browser, host.id, detail);
  await button(owner, "모임 관리").click();
  await expectPath(owner, manage);
  await expect(heading(owner, "확인할 신청 1건")).toBeVisible();
  await owner.getByRole("link", { name: new RegExp(`${me.nickname}.*첫 참여`) }).click();
  await expect(heading(owner, me.nickname)).toBeVisible();
  await expect(owner.getByText("잘 부탁드려요")).toBeVisible();
  await expect(owner.getByText("C (자가 신고) · 여성")).toBeVisible();
  await expect(owner.getByText("구력")).toHaveCount(0);
  await button(owner, "승인").click();
  await expectPath(owner, manage);
  await expect(owner.getByText(`${me.nickname} 님을 승인했어요`).first()).toBeVisible();
  await expect(heading(owner, "참가자 1명")).toBeVisible();
  await expect(owner.getByText("아직 확인할 신청이 없어요")).toBeVisible();
  await expect(owner.getByText("B~C 1/4명 · D~초심 0/2명")).toBeVisible();

  await page.goto("/my-meetups");
  const mine = page.getByRole("link", { name: /참가 확정/ });
  await expect(mine).toHaveCount(1);
  await mine.click();
  await expectPath(page, detail);
  await expect(heading(page, "참가가 확정됐어요")).toBeVisible();
  await expect(page.getByText("3자리")).toBeVisible();
  await expect(page.getByText("B 1명 · C 4명")).toBeVisible();
  await button(page, "참가 취소").click();
  await expect(sheet(page)).toContainText("지금 취소하면 늦은 취소로 기록되지 않아요");
  await button(page, "참가 취소하기").click();
  await expect(page.getByText("참가를 취소했어요").first()).toBeVisible();
  await expect(page.getByText("4자리")).toBeVisible();

  await link(page, "신청하기").click();
  await button(page, "신청 보내기").click();
  await expect(heading(page, "승인을 기다리고 있어요")).toBeVisible();

  await comeBack(owner);
  await expect(heading(owner, "취소한 사람 1명")).toBeVisible();
  await owner.getByRole("link", { name: new RegExp(me.nickname) }).click();
  await button(owner, "거절").click();
  await expect(sheet(owner)).toContainText("되돌릴 수 없고");
  await button(owner, "거절하기").click();
  await expectPath(owner, manage);
  await expect(heading(owner, "확인할 신청 0건")).toBeVisible();

  await comeBack(page);
  await expect(heading(page, "이번에는 함께하지 못해요")).toBeVisible();
  await expect(link(page, "신청하기")).toHaveCount(0);
  await link(page, "비슷한 모임 보기").click();
  await expectPath(page, `/?area=11380&date=${dayOf(at(7, 10))}`);
  await owner.context().close();
});

test("주최자가 마감하면 받은 신청만 승인할 수 있고, 취소하면 참가자에게 알린다", async ({
  page,
  browser,
}) => {
  test.slow();
  const [host, going, waiting] = await Promise.all([newHost(), guestOf(), guestOf()]);
  const id = await host.open();
  await going.apply(id);
  await host.approveAll(id);
  await waiting.apply(id);

  await logIn(page, host.id, `/m/${id}/manage`);
  await button(page, "모집 마감하기").click();
  await expect(sheet(page)).toContainText("다시 모집할 수 없어요");
  await button(page, "마감하기").click();
  await expect(page.getByText("모집을 마감했어요").first()).toBeVisible();
  await expect(button(page, "모집 마감하기")).toHaveCount(0);
  await expect(heading(page, "확인할 신청 1건")).toBeVisible();

  // 마감한 글은 검색에서 빠지고, 신청이나 참가를 취소하면 다시 신청할 수 없다고 알린다.
  const html = async () => (await page.request.get(`/m/${id}`)).text();
  expect(await html()).toMatch(/name="robots" content="noindex/);
  const guest = await another(browser, going.id, `/m/${id}`);
  await button(guest, "참가 취소").click();
  await expect(sheet(guest)).toContainText("모집이 마감돼 다시 신청할 수 없어요");
  await button(guest, "그대로 두기").click();

  await button(page, "모임 취소하기").click();
  await expect(sheet(page)).toContainText("기다리는 신청 1건과 참가자 1명도 함께 취소되고");
  await sheet(page).getByRole("button", { name: "모임 취소하기" }).click();
  await expect(heading(page, "취소된 모임이에요")).toBeVisible();
  await expect(button(page, "모임 취소하기")).toHaveCount(0);
  expect(await html()).toContain("[취소]");

  await comeBack(guest);
  await expect(heading(guest, "주최자가 모임을 취소했어요")).toBeVisible();
  await expect(guest.getByText("내 취소 기록에는 남지 않아요")).toBeVisible();
  await expect(link(guest, "다른 모임 보기")).toBeVisible();
  await guest.goto("/my-meetups");
  await expect(guest.getByRole("link", { name: /취소된 모임/ })).toHaveCount(1);
  await guest.context().close();
});

test("한마디는 새로 고쳐도 남고, 답을 놓쳐도 신청은 하나다", async ({ page }) => {
  const [host, me] = await Promise.all([newHost(), guestOf()]);
  const id = await host.open();
  await logIn(page, me.id, `/m/${id}`);
  await link(page, "신청하기").click();
  await message(page).fill("처음이에요");
  await page.reload();
  await expect(message(page)).toHaveValue("처음이에요");

  // api에는 들어갔지만 답만 놓친다.
  await page.route("**/applications", async (route) => {
    await route.fetch();
    await route.abort();
  });
  await button(page, "신청 보내기").click();
  await expect(alert(page)).toContainText("인터넷 연결을 확인");
  await expect(message(page)).toHaveValue("처음이에요");
  await page.unroute("**/applications");
  await button(page, "신청 보내기").click();
  await expectPath(page, `/m/${id}`);
  await expect(page.getByText("신청을 보냈어요").first()).toBeVisible();
  await expect(heading(page, "승인을 기다리고 있어요")).toBeVisible();
  expect(await page.evaluate(() => JSON.stringify(sessionStorage))).not.toContain("처음이에요");

  await button(page, "신청 취소").click();
  await expect(sheet(page)).toContainText("자리가 남아 있으면 다시 신청할 수 있어요");
  await button(page, "신청 취소하기").click();
  await expect(link(page, "신청하기")).toBeVisible();
  await link(page, "신청하기").click();
  await expect(message(page)).toHaveValue("");
});

test("한마디는 다시 로그인해도 남지만 다른 회원에게는 나오지 않고, 나가면 지워진다", async ({
  page,
  context,
}) => {
  const [host, me, other] = await Promise.all([newHost(), guestOf(), guestOf()]);
  const id = await host.open();
  const apply = `/m/${id}/apply`;
  const relogin = async (memberId: string) => {
    await context.clearCookies();
    await page.reload();
    await link(page, "가입하고 시작하기").click();
    await loginWithKakao(page, memberId);
    await expectPath(page, apply);
  };
  await logIn(page, me.id, apply);
  await message(page).fill("비밀 이야기");
  await relogin(me.id);
  await expect(message(page)).toHaveValue("비밀 이야기");
  await relogin(other.id);
  await expect(message(page)).toHaveValue("");
  expect(await page.evaluate(() => JSON.stringify(sessionStorage))).not.toContain("비밀");

  await message(page).fill("그만둘래요");
  await button(page, "뒤로").click();
  await expectPath(page, `/m/${id}`);
  await link(page, "신청하기").click();
  await expect(message(page)).toHaveValue("");
});

test("겹치는 모임과 늦은 취소를 알리되 신청은 막지 않는다", async ({ page }) => {
  const [host, other, me] = await Promise.all([newHost(), newHost(), guestOf()]);
  const soon = { startAt: inHours(5), endAt: inHours(8) };
  const [id, overlapping] = await Promise.all([host.open(soon), other.open(soon)]);
  await me.apply(overlapping);
  await logIn(page, me.id, `/m/${id}`);
  await link(page, "신청하기").click();
  await expect(heading(page, "같은 시간에 신청한 모임이 있어요")).toBeVisible();
  await expect(page.getByText("승인된 뒤 취소하면 늦은 취소로 기록돼요")).toBeVisible();
  await message(page).fill("보고 올게요");
  await link(page, "그 모임 보기").click();
  await expectPath(page, `/m/${overlapping}`);
  await page.goBack();
  await expect(message(page)).toHaveValue("보고 올게요");
  await other.approveAll(overlapping);
  await comeBack(page);
  await expect(heading(page, "같은 시간에 가기로 한 모임이 있어요")).toBeVisible();
  await button(page, "신청 보내기").click();
  await expect(heading(page, "승인을 기다리고 있어요")).toBeVisible();

  await host.approveAll(id);
  await comeBack(page);
  await button(page, "참가 취소").click();
  await expect(sheet(page)).toContainText("시작까지 24시간이 남지 않아 늦은 취소로 기록돼요");
  await button(page, "참가 취소하기").click();
  await expect(page.getByText("참가를 취소했어요. 늦은 취소로 기록됐어요").first()).toBeVisible();
});

test("그사이 상황이 바뀌면 이유를 알리고 지금 상태를 보여준다", async ({ page }) => {
  const [host, me] = await Promise.all([newHost(), guestOf()]);
  const [id, closing] = await Promise.all([
    host.open(),
    host.open({ startAt: at(8, 10), endAt: at(8, 13) }),
  ]);
  await me.apply(id);
  await logIn(page, me.id, `/m/${id}`);
  await button(page, "신청 취소").click();
  await host.approveAll(id);
  await button(page, "신청 취소하기").click();
  await expect(sheet(page)).toContainText("취소하지 못했어요");
  await button(page, "확인했어요").click();
  await expect(heading(page, "참가가 확정됐어요")).toBeVisible();

  await page.goto(`/m/${closing}`);
  await link(page, "신청하기").click();
  await expect(button(page, "신청 보내기")).toBeVisible();
  await host.close(closing);
  await button(page, "신청 보내기").click();
  await expect(sheet(page)).toContainText("신청하지 못했어요");
  await button(page, "확인했어요").click();
  await expectPath(page, `/m/${closing}`);
  await expect(button(page, "모집이 끝났어요")).toBeVisible();
  // 신청할 수 없는 회원이 주소로 바로 열어도 상세로 온다.
  await page.goto(`/m/${closing}/apply`);
  await expectPath(page, `/m/${closing}`);
});

test("자리가 찼거나 이미 처리한 신청이면 이유를 보여준다", async ({ page }) => {
  const [host, first, second, third] = await Promise.all([
    newHost(),
    guestOf(),
    guestOf(),
    guestOf(),
  ]);
  const slots = [{ minSkillLevel: "C", maxSkillLevel: "B", capacity: 1 }];
  const id = await host.open({ slots });
  const { applicationId } = await first.apply(id);
  await second.apply(id);
  const { applicationId: gone } = await third.apply(id);
  const manage = `/m/${id}/manage`;
  await logIn(page, host.id, `${manage}/${applicationId}`);

  // 잠깐 처리하지 못했으면 그 자리에서 다시 누른다.
  await page.route("**/approve", (route) =>
    route.fulfill({ status: 503, json: { code: "SERVICE_BUSY", message: "잠시 후 다시 시도해 주세요" } }),
  );
  await button(page, "승인").click();
  await expect(alert(page)).toHaveText("잠시 후 다시 시도해 주세요");
  await page.unroute("**/approve");
  await button(page, "승인").click();
  await expectPath(page, manage);

  await page.getByRole("link", { name: new RegExp(second.nickname) }).click();
  await expect(
    page.getByText("B~C 자리가 모두 찼어요. 자리가 나면 승인할 수 있어요"),
  ).toBeVisible();
  await expect(button(page, "승인")).toHaveAttribute("aria-disabled", "true");
  await button(page, "거절").click();
  await button(page, "거절하기").click();
  await expectPath(page, manage);

  await page.getByRole("link", { name: new RegExp(third.nickname) }).click();
  await expect(heading(page, third.nickname)).toBeVisible();
  await third.withdraw(id);
  await button(page, "거절").click();
  await button(page, "거절하기").click();
  await expect(sheet(page)).toContainText("거절하지 못했어요");
  await button(page, "확인했어요").click();
  await expectPath(page, manage);
  await expect(heading(page, "확인할 신청 0건")).toBeVisible();

  await page.goto(`${manage}/${gone}`);
  await expect(heading(page, "확인할 신청이 아니에요")).toBeVisible();
  await button(page, "모임 관리").click();
  await expectPath(page, manage);
});

test("주최자가 아니면 신청자와 참가자를 볼 수 없고, 비회원은 아무 기록도 받지 않는다", async ({
  page,
  browser,
}) => {
  const [host, going, waiting, stranger] = await Promise.all([
    newHost(),
    guestOf(),
    guestOf(),
    guestOf(),
  ]);
  const id = await host.open();
  await going.apply(id);
  await host.approveAll(id);
  const { applicationId } = await waiting.apply(id, "주최자에게만");
  const secrets = [going.nickname, waiting.nickname, "주최자에게만"];

  const received: string[] = [];
  const watch = (target: Page) =>
    target.on("response", async (response) => {
      if (/html|x-component|json/.test(response.headers()["content-type"] ?? "")) {
        received.push(await response.text().catch(() => ""));
      }
    });
  watch(page);
  await logIn(page, stranger.id, `/m/${id}/manage`);
  for (const path of [`/m/${id}/manage`, `/m/${id}/manage/${applicationId}`]) {
    await page.goto(path);
    await expect(button(page, "다시 불러오기")).toBeVisible();
    received.push(await page.content());
  }

  const guest = await (await browser.newContext()).newPage();
  watch(guest);
  await guest.goto(`/m/${id}`);
  await expect(link(guest, "신청하기")).toBeVisible();
  received.push(await guest.content());
  await guest.context().close();
  for (const secret of secrets) expect(received.join("")).not.toContain(secret);
});

test("내 모임은 예정과 지난으로 나뉘고, 연 모임은 관리로 간다", async ({ page }) => {
  const [host, me] = await Promise.all([newHost(), guestOf()]);
  const places = { mine: newPlace(), ended: newPlace(), playing: newPlace() };
  const [ended, playing] = await Promise.all([
    host.open({ placeName: places.ended }),
    host.open({ placeName: places.playing, startAt: at(9, 10), endAt: at(9, 13) }),
  ]);
  for (const id of [ended, playing]) {
    await me.apply(id);
    await host.approveAll(id);
  }
  const mine = await me.open({ placeName: places.mine, startAt: at(10, 10), endAt: at(10, 13) });
  await host.apply(mine);
  change(ended, "ended");
  change(playing, "started");

  await logIn(page, me.id, "/my-meetups");
  const cards = page.locator("main li a");
  await expect(cards).toHaveText([
    new RegExp(`진행 중.*${places.playing}`),
    new RegExp(`확인할 신청 1건.*${places.mine}`),
  ]);
  await button(page, "지난").click();
  await expect(cards).toHaveText([new RegExp(`참가한 모임.*${places.ended}`)]);
  await cards.click();
  await expect(heading(page, "참가한 모임이에요")).toBeVisible();
  await expect(button(page, "참가 취소")).toHaveCount(0);
  await page.goBack();
  await expectPath(page, "/my-meetups?when=past");
  await expect(cards).toHaveCount(1);

  await page.goto(`/m/${playing}`);
  await expect(page.getByText("시작한 모임은 취소할 수 없어요")).toBeVisible();
  await page.goto("/my-meetups");
  await cards.nth(1).click();
  await expectPath(page, `/m/${mine}/manage`);
  await button(page, "모집 글 보기").click();
  await expectPath(page, `/m/${mine}`);
  await button(page, "모임 관리").click();
  await expectPath(page, `/m/${mine}/manage`);

  await page.goto("/me");
  await button(page, "로그아웃").click();
  await button(page, "로그아웃하기").click();
  await expect(heading(page, "가입하면 쓸 수 있어요")).toBeVisible();
  await page.goto("/my-meetups");
  await expect(heading(page, "가입하면 쓸 수 있어요")).toBeVisible();
  await expect(page.getByText(places.mine)).toHaveCount(0);
});

test("내 모임을 이어서 불러오고 뒤로 오면 보던 자리다. 없으면 안내한다", async ({ page }) => {
  test.slow();
  const me = await guestOf();
  const hosts = await Promise.all([newHost(), newHost(), newHost()]);
  await Promise.all(
    hosts.map(async (host, h) => {
      for (let i = 0; i < 8; i++) {
        const day = 12 + i * 3 + h;
        const id = await host.open({ startAt: at(day, 10), endAt: at(day, 13) });
        // 같은 회원의 신청이 겹치면 api가 기다리게 하므로 차례로 보낸다.
        await me.apply(id);
      }
    }),
  );
  await logIn(page, me.id, "/my-meetups");
  const cards = page.locator("main li a");
  await expect(async () => {
    await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight));
    expect(await cards.count()).toBe(24);
  }).toPass({ intervals: [100] });
  const hrefs = await cards.evaluateAll((items) => items.map((item) => item.getAttribute("href")));
  expect(new Set(hrefs).size).toBe(24);
  await cards.nth(18).scrollIntoViewIfNeeded();
  const before = await page.evaluate(() => window.scrollY);
  await cards.nth(18).click();
  await expect(heading(page, "승인을 기다리고 있어요")).toBeVisible();
  await page.goBack();
  await expect(cards).toHaveCount(24);
  await expect
    .poll(async () => Math.abs((await page.evaluate(() => window.scrollY)) - before))
    .toBeLessThan(5);

  await button(page, "지난").click();
  await expect(heading(page, "지난 모임이 없어요")).toBeVisible();
});

test("새 화면도 누르는 영역이 44 이상이고 너비 320에서 넘치지 않는다", async ({ page }) => {
  const [host, me] = await Promise.all([
    newHost(),
    newHost({
      skillLevel: "C",
      careerMonths: 30,
      lessonMonths: 6,
      introduction: "가".repeat(300),
      optionalInfoConsent: { version: "2026-12-01" },
    }),
  ]);
  const id = await host.open({ placeName: "가".repeat(30) });
  await logIn(page, me.id, `/m/${id}/apply`);
  await page.setViewportSize({ width: 320, height: 640 });
  const check = async (name: string) => {
    expect(await page.evaluate(() => document.documentElement.scrollWidth), name).toBeLessThanOrEqual(
      320,
    );
    const small = await page.evaluate(() =>
      [...document.querySelectorAll<HTMLElement>("main a, main button, main + div *, dialog[open] button")]
        .filter((target) => target.matches("a, button") && target.checkVisibility())
        .map((target) => ({ text: target.innerText, box: target.getBoundingClientRect() }))
        .filter(({ box }) => Math.min(box.width, box.height) < 43.9)
        .map(({ text, box }) => `${text} ${box.width}x${box.height}`),
    );
    expect(small, name).toEqual([]);
  };
  await message(page).fill("가".repeat(200));
  await check("신청하기");
  await button(page, "신청 보내기").click();
  await button(page, "신청 취소").click();
  await check("신청 취소 창");
  await page.goto("/my-meetups");
  await expect(page.getByRole("link", { name: /승인 대기/ })).toBeVisible();
  await check("내 모임");

  await page.context().clearCookies();
  await logIn(page, host.id, `/m/${id}/manage`);
  await expect(heading(page, "확인할 신청 1건")).toBeVisible();
  await check("모임 관리");
  await page.getByRole("link", { name: new RegExp(me.nickname) }).click();
  await expect(page.getByText("2년 6개월")).toBeVisible();
  await check("신청자");
});

test("신청한 뒤 급수를 바꾸면 주최자에게 두 급수가 모두 보인다", async ({ page }) => {
  const [host, me] = await Promise.all([newHost(), guestOf()]);
  const id = await host.open();
  const { applicationId } = await me.apply(id);
  await me.setLevel("A");
  await logIn(page, host.id, `/m/${id}/manage/${applicationId}`);
  await expect(page.getByText("신청할 때 C · 지금 A")).toBeVisible();
  await expect(page.getByText(/^급수를 \d+년 \d+월 \d+일에 바꿨어요$/)).toBeVisible();
  // 구간은 신청할 때의 급수를 따른다.
  await expect(page.getByRole("listitem")).toContainText("B~C");
});

test("프로필을 끝내지 않은 회원과 이미 회원인 사람도 신청하기에서 보던 글로 돌아온다", async ({
  page,
  browser,
}) => {
  const [host, strong] = await Promise.all([newHost(), newHost({ skillLevel: "S" })]);
  const id = await host.open();
  const detail = `/m/${id}`;
  const me = newMember();
  await page.goto("/login");
  await loginWithKakao(page, me.id);
  await agreeToTerms(page);
  await expect(page.getByLabel("닉네임")).toBeVisible();
  await page.goto(detail);
  await link(page, "신청하기").click();
  await expectPath(page, `/signup/profile?from=${encodeURIComponent(detail)}`);
  await fillProfile(page, me.nickname);
  await expectPath(page, detail);
  await expect(link(page, "신청하기")).toHaveAttribute("href", `${detail}/apply`);

  for (const [memberId, name] of [
    [host.id, "모임 관리"],
    [strong.id, "S 급수는 모집하지 않아요"],
  ]) {
    const other = await (await browser.newContext()).newPage();
    await other.goto(detail);
    await link(other, "신청하기").click();
    await loginWithKakao(other, memberId);
    await expectPath(other, detail);
    await expect(button(other, name)).toBeVisible();
    // 뒤로 가도 로그인 화면에 머물지 않는다.
    await other.goBack();
    await expect(link(other, "카카오 로그인")).toHaveCount(0);
    await expect(other).not.toHaveURL(/\/(login|signup)/);
    await other.context().close();
  }
});

test("취소를 확인하는 사이 24시간 전이 지나면 서버의 결과대로 알린다", async ({ page }) => {
  const [host, me] = await Promise.all([newHost(), guestOf()]);
  const id = await host.open();
  await me.apply(id);
  await host.approveAll(id);
  await logIn(page, me.id, `/m/${id}`);
  await button(page, "참가 취소").click();
  await expect(sheet(page)).toContainText("지금 취소하면 늦은 취소로 기록되지 않아요");
  // 확인하는 사이 시간이 지난 것을 응답으로 흉내 낸다.
  await page.route("**/participants/me", async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, json: { ...(await response.json()), lateCancellation: true } });
  });
  await button(page, "참가 취소하기").click();
  await expect(page.getByText("참가를 취소했어요. 늦은 취소로 기록됐어요").first()).toBeVisible();
});

test("승인의 답을 놓친 뒤 다시 누르면 실제로 승인됐을 때만 성공으로 보여준다", async ({ page }) => {
  const guests = await Promise.all([guestOf(), guestOf(), guestOf()]);
  const [approved, withdrawn, elsewhere] = guests;
  const host = await newHost();
  const id = await host.open();
  const manage = `/m/${id}/manage`;
  const open = async (guest: (typeof guests)[number]) => {
    await guest.apply(id);
    await comeBack(page);
    await page.getByRole("link", { name: new RegExp(guest.nickname) }).click();
    await expect(heading(page, guest.nickname)).toBeVisible();
  };
  const refused = async () => {
    await expect(sheet(page)).toContainText("승인하지 못했어요");
    await expect(sheet(page)).toContainText("이미 처리한 신청이에요");
    await button(page, "확인했어요").click();
    await expectPath(page, manage);
  };
  await logIn(page, host.id, manage);

  // api는 승인했지만 답만 놓친다. 승인됐는지 확인하지 못하는 동안에는 성공이라고 하지 않는다.
  await open(approved);
  await page.route("**/approve", async (route) => {
    await route.fetch();
    await route.abort();
  });
  await page.route("**/applications?status=APPROVED", (route) => route.abort());
  await button(page, "승인").click();
  await expect(alert(page)).toContainText("인터넷 연결을 확인");
  await page.unroute("**/approve");
  const checked = page.waitForEvent("requestfailed", (request) =>
    request.url().endsWith("status=APPROVED"),
  );
  await button(page, "승인").click();
  await checked;
  await expect(alert(page)).toContainText("인터넷 연결을 확인");
  await expect(sheet(page)).toHaveCount(0);
  await page.unroute("**/applications?status=APPROVED");
  await button(page, "승인").click();
  await expectPath(page, manage);
  await expect(page.getByText(`${approved.nickname} 님을 승인했어요`).first()).toBeVisible();
  await expect(heading(page, "참가자 1명")).toBeVisible();

  // 승인이 닿지 않았고 그사이 신청자가 취소했다.
  await open(withdrawn);
  await page.route("**/approve", (route) => route.abort());
  await button(page, "승인").click();
  await expect(alert(page)).toContainText("인터넷 연결을 확인");
  await page.unroute("**/approve");
  await withdrawn.withdraw(id);
  await button(page, "승인").click();
  await refused();

  // 답을 놓친 적이 없으면 다른 기기에서 승인했어도 이유를 알린다.
  await open(elsewhere);
  await host.approveAll(id);
  await button(page, "승인").click();
  await refused();
});

test("신청하기로 돌아오지 않으면 한마디를 지운다", async ({ page, context }) => {
  const [host, other, me] = await Promise.all([newHost(), newHost(), guestOf()]);
  const [id, overlapping] = await Promise.all([host.open(), other.open()]);
  await me.apply(overlapping);
  const apply = `/m/${id}/apply`;
  const saved = () => page.evaluate(() => JSON.stringify(sessionStorage));
  await logIn(page, me.id, apply);

  await message(page).fill("보고 올게요");
  await link(page, "그 모임 보기").click();
  await expectPath(page, `/m/${overlapping}`);
  await expect(button(page, "신청 취소")).toBeVisible();
  await page.reload();
  await expect(button(page, "신청 취소")).toBeVisible();
  expect(await saved()).toContain("보고 올게요");
  await page.goto("/my-meetups");
  await expect.poll(saved).not.toContain("보고 올게요");

  await page.goto(apply);
  await expect(message(page)).toHaveValue("");
  await message(page).fill("로그인하고 올게요");
  await context.clearCookies();
  await page.reload();
  await link(page, "가입하고 시작하기").click();
  await expect(link(page, "카카오 로그인")).toBeVisible();
  expect(await saved()).toContain("로그인하고 올게요");
  await page.goto("/");
  await expect.poll(saved).not.toContain("로그인하고 올게요");
});

/** 몇 시간 뒤의 정각(UTC). */
function inHours(hours: number): string {
  const date = new Date(Date.now() + hours * 60 * 60 * 1000);
  date.setUTCMinutes(0, 0, 0);
  return date.toISOString().replace(".000Z", "Z");
}
