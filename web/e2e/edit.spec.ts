import { type Browser, expect, type Page, test } from "@playwright/test";
import { expectPath, logIn, newMember } from "./helpers";
import { change, newHost, soon } from "./meetups";

const sheet = (page: Page) => page.getByRole("dialog");
const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const link = (page: Page, name: string) => page.getByRole("link", { name, exact: true });
const heading = (page: Page, name: string) => page.getByRole("heading", { name, exact: true });
const place = (page: Page) => page.getByLabel("체육관과 코트");
const newPlace = () => `체육관${newMember().id}`;
const guestOf = () => newHost({ skillLevel: "C" });

async function another(browser: Browser, id: string, path: string) {
  const page = await (await browser.newContext()).newPage();
  await logIn(page, id, path);
  return page;
}

const comeBack = (page: Page) =>
  page.evaluate(() => document.dispatchEvent(new Event("visibilitychange")));

/** 모임 관리에서 장소를 고쳐 저장하기 직전까지 간다. */
async function changePlace(page: Page, name: string) {
  await link(page, "모집 글 수정").click();
  await changePlaceFrom(page, name);
}

/** 수정 화면의 첫 단계에서 장소를 고쳐 `수정하기`를 누른다. */
async function changePlaceFrom(page: Page, name: string) {
  await place(page).fill(name);
  await button(page, "다음").click();
  await button(page, "다음").click();
  await button(page, "수정하기").click();
}

const fits = async (page: Page) => {
  const size = page.viewportSize()!;
  await page.setViewportSize({ width: 320, height: size.height });
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320);
  await page.setViewportSize(size);
};

test("장소를 고치면 신청자와 참가자가 알 수 있고, 24시간 안에 취소해도 늦은 취소가 아니다", async ({
  page,
  browser,
}) => {
  test.slow();
  const [host, going, waiting] = await Promise.all([newHost(), guestOf(), guestOf()]);
  const [before, after] = [newPlace(), newPlace()];
  // 시작까지 24시간이 남지 않은 글.
  const id = await host.open({ placeName: before, startAt: soon(5), endAt: soon(8) });
  await going.apply(id);
  await host.approveAll(id);
  await waiting.apply(id);

  const detail = `/m/${id}`;
  await logIn(page, host.id, detail);
  await expect(page.getByText(`은평구 ${before}`)).toBeVisible();
  await button(page, "모임 관리").click();
  await changePlace(page, after);
  await expect(sheet(page)).toContainText("장소를 바꿀까요?");
  await expect(sheet(page)).toContainText("기다리는 신청자 1명과 참가자 1명에게 알려요");
  await sheet(page).getByRole("button", { name: "수정하기" }).click();
  await expectPath(page, `${detail}/manage`);
  await expect(page.getByText("모집 글을 수정했어요").first()).toBeVisible();
  await expect(page.getByText(`은평구 ${after}`)).toBeVisible();
  // 신청과 참가는 그대로다.
  await expect(heading(page, "확인할 신청 1건")).toBeVisible();
  await expect(heading(page, "참가자 1명")).toBeVisible();

  // 고치기 전에 본 상세로 돌아가도 옛 내용이 잠깐이라도 나오지 않는다.
  await page.route(`**/api/meetups/${id}`, () => {});
  await page.goBack();
  await expectPath(page, detail);
  await expect(page.getByText(`은평구 ${after}`)).toBeVisible();

  const html = await (await page.request.get(detail)).text();
  expect(html).toMatch(new RegExp(`property="og:title" content="[^"]*${after}"`));
  expect(html).not.toContain(before);

  const waiter = await another(browser, waiting.id, "/my-meetups");
  await expect(waiter.getByText("장소가 바뀌었어요")).toBeVisible();
  await waiter.context().close();

  const guest = await another(browser, going.id, detail);
  await expect(heading(guest, "신청한 뒤 바뀌었어요")).toBeVisible();
  await expect(guest.getByText(`은평구 ${before}`)).toBeVisible();
  await fits(guest);
  await button(guest, "참가 취소").click();
  await expect(sheet(guest)).toContainText("일시나 장소가 바뀐 모임이라 늦은 취소로 기록되지 않아요");
  await button(guest, "참가 취소하기").click();
  await expect(guest.getByText("참가를 취소했어요", { exact: true }).first()).toBeVisible();
  await expect(heading(guest, "신청한 뒤 바뀌었어요")).toHaveCount(0);
  await guest.context().close();
});

test("바꿨다가 원래대로 돌리면 바뀐 표시와 늦은 취소의 예외가 사라진다", async ({ page }) => {
  const [host, going] = await Promise.all([newHost(), guestOf()]);
  const before = newPlace();
  const id = await host.open({ placeName: before, startAt: soon(5), endAt: soon(8) });
  await going.apply(id);
  await host.approveAll(id);
  await host.update(id, { placeName: newPlace() });
  await logIn(page, going.id, `/m/${id}`);
  await expect(heading(page, "신청한 뒤 바뀌었어요")).toBeVisible();

  await host.update(id, { placeName: before, feeWon: 5000 });
  await comeBack(page);
  await expect(page.getByText("5,000원").first()).toBeVisible();
  await expect(page.locator("dt")).toHaveText(["참가비"]);
  await button(page, "참가 취소").click();
  await expect(sheet(page)).toContainText("늦은 취소로 기록돼요");
});

test("신청자가 벗어나는 변경은 막히고, 먼저 고친 글은 덮어쓰지 않는다", async ({ page }) => {
  const [host, waiting] = await Promise.all([newHost(), guestOf()]);
  const id = await host.open({ placeName: newPlace() });
  await waiting.apply(id);
  await logIn(page, host.id, `/m/${id}/manage`);

  await link(page, "모집 글 수정").click();
  await fits(page);
  await button(page, "다음").click();
  await page.getByRole("group", { name: "1번째 구간" }).getByRole("button", { name: "삭제" }).click();
  await button(page, "다음").click();
  await button(page, "수정하기").click();
  await expect(heading(page, "어떤 급수가 몇 명 필요한가요?")).toBeVisible();
  await expect(page.locator("p[role=alert]")).toBeVisible();

  const other = newPlace();
  await host.update(id, { placeName: other });
  await button(page, "다음").click();
  await button(page, "수정하기").click();
  await expect(sheet(page)).toContainText("그사이 글이 바뀌었어요");
  await button(page, "확인했어요").click();
  await expect(place(page)).toHaveValue(other);
});

test("고치던 내용은 새로 고쳐도 남고, 나가거나 다른 회원이면 나오지 않는다", async ({ page }) => {
  const host = await newHost();
  const before = newPlace();
  const id = await host.open({ placeName: before });
  const edit = `/m/${id}/edit`;
  await logIn(page, host.id, `/m/${id}/manage`);
  await link(page, "모집 글 수정").click();
  await place(page).fill("고치는 중");
  await page.reload();
  await expect(place(page)).toHaveValue("고치는 중");
  await page.goto("/meetups/new");
  await expect(place(page)).toHaveValue("");
  await page.goto(edit);
  await expect(place(page)).toHaveValue(before);

  await place(page).fill("고치는 중");
  await page.context().clearCookies();
  await logIn(page, (await newHost()).id, edit);
  await expect(page.getByText("내가 연 모임만 수정할 수 있어요")).toBeVisible();
  await expect(page.getByText("고치는 중")).toHaveCount(0);
});

test("참가자를 내보내면 이유가 보이고 다시 신청할 수 없다", async ({ page, browser }) => {
  test.slow();
  const [host, going] = await Promise.all([newHost(), guestOf()]);
  const id = await host.open({ placeName: newPlace() });
  await going.apply(id);
  await host.approveAll(id);
  await host.close(id);
  const detail = `/m/${id}`;

  await logIn(page, host.id, `${detail}/manage`);
  await expect(page.getByText("B~C 1/4명 · D~초심 0/2명")).toBeVisible();
  await button(page, `${going.nickname} 내보내기`).click();
  await expect(sheet(page)).toContainText("모집이 마감돼 새 신청은 받을 수 없어요");
  await sheet(page).getByLabel("모임 계획이 바뀌었어요").check();
  await sheet(page).getByRole("button", { name: "내보내기", exact: true }).click();
  await expect(page.getByText(`${going.nickname} 님을 내보냈어요`).first()).toBeVisible();
  await expect(heading(page, "내보낸 사람 1명")).toBeVisible();
  await expect(heading(page, "취소한 사람 1명")).toHaveCount(0);
  await expect(page.getByText("늦은 취소")).toHaveCount(0);
  await expect(page.getByText("B~C 0/4명 · D~초심 0/2명")).toBeVisible();

  const guest = await another(browser, going.id, "/my-meetups");
  await guest.getByRole("link", { name: /참가 제외됨/ }).click();
  await expectPath(guest, detail);
  await expect(heading(guest, "주최자가 참가를 취소했어요")).toBeVisible();
  await expect(guest.getByText("이유: 모임 계획이 바뀌었어요.")).toBeVisible();
  await expect(link(guest, "비슷한 모임 보기")).toBeVisible();
  await expect(link(guest, "신청하기")).toHaveCount(0);
  expect(await (await page.request.get(detail)).text()).not.toContain("모임 계획이 바뀌었어요");

  await host.cancel(id);
  await comeBack(guest);
  await expect(heading(guest, "취소된 모임이에요")).toBeVisible();
  await guest.goto("/my-meetups");
  await expect(guest.getByRole("link", { name: /참가 제외됨/ })).toBeVisible();
  await guest.context().close();
});

test("시작하거나 취소한 모임은 고치거나 내보낼 수 없다", async ({ page }) => {
  const [host, going] = await Promise.all([newHost(), guestOf()]);
  const id = await host.open({ placeName: newPlace() });
  await going.apply(id);
  await host.approveAll(id);
  change(id, "started");
  await logIn(page, host.id, `/m/${id}/manage`);
  await expect(heading(page, "참가자 1명")).toBeVisible();
  await expect(link(page, "모집 글 수정")).toHaveCount(0);
  await expect(button(page, `${going.nickname} 내보내기`)).toHaveCount(0);
  await page.goto(`/m/${id}/edit`);
  await expect(page.getByText("시작한 모임은 수정할 수 없어요")).toBeVisible();
});

/** 저장은 됐지만 답을 받지 못하게 한다. */
const loseAnswer = (page: Page, url: string, method: string) =>
  page.route(url, async (route) => {
    if (route.request().method() !== method) return route.fallback();
    await route.fetch();
    await route.abort();
    await page.unroute(url);
  });

test("수정과 내보내기의 답을 놓친 뒤 다시 눌러도 오류로 보이지 않는다", async ({ page }) => {
  const [host, going] = await Promise.all([newHost(), guestOf()]);
  const after = newPlace();
  const id = await host.open({ placeName: newPlace() });
  await going.apply(id);
  await host.approveAll(id);
  await logIn(page, host.id, `/m/${id}/manage`);

  await loseAnswer(page, `**/api/meetups/${id}`, "PATCH");
  await changePlace(page, after);
  await sheet(page).getByRole("button", { name: "수정하기" }).click();
  await expect(page.getByText("인터넷 연결을 확인")).toBeVisible();
  await button(page, "수정하기").click();
  await sheet(page).getByRole("button", { name: "수정하기" }).click();
  await expectPath(page, `/m/${id}/manage`);
  await expect(page.getByText(`은평구 ${after}`)).toBeVisible();

  const remove = async () => {
    await button(page, `${going.nickname} 내보내기`).click();
    await sheet(page).getByLabel("그 밖의 이유").check();
    await sheet(page).getByRole("button", { name: "내보내기", exact: true }).click();
  };
  await loseAnswer(page, "**/api/participants/*/remove", "POST");
  await remove();
  await expect(page.getByText("인터넷 연결을 확인")).toBeVisible();
  await remove();
  await expect(page.getByText(`${going.nickname} 님을 내보냈어요`).first()).toBeVisible();
  await expect(heading(page, "내보낸 사람 1명")).toBeVisible();
});

test("일시가 바뀌기 전에 신청한 사람만 바뀐 것을 보고 늦은 취소의 예외가 된다", async ({
  page,
  browser,
}) => {
  test.slow();
  const [host, early, late] = await Promise.all([newHost(), guestOf(), guestOf()]);
  const [startAt, before, after] = [soon(5), soon(8), soon(9)];
  const id = await host.open({ placeName: newPlace(), startAt, endAt: before });
  await early.apply(id);
  await host.update(id, { endAt: after });
  await late.apply(id);
  // 둘 다 바뀐 뒤에 승인된다.
  await host.approveAll(id);

  await logIn(page, early.id, `/m/${id}`);
  await expect(heading(page, "신청한 뒤 바뀌었어요")).toBeVisible();
  await expect(page.locator("dt")).toHaveText(["일시"]);
  await button(page, "참가 취소").click();
  await expect(sheet(page)).toContainText("늦은 취소로 기록되지 않아요");

  const other = await another(browser, late.id, `/m/${id}`);
  await expect(heading(other, "참가가 확정됐어요")).toBeVisible();
  await expect(heading(other, "신청한 뒤 바뀌었어요")).toHaveCount(0);
  await button(other, "참가 취소").click();
  await expect(sheet(other)).toContainText("늦은 취소로 기록돼요");
  await other.context().close();
});

test("마감한 글은 고쳐도 마감인 채이고 검색에서 빠져 있다", async ({ page }) => {
  const host = await newHost();
  const after = newPlace();
  const id = await host.open({ placeName: newPlace() });
  await host.close(id);
  await logIn(page, host.id, `/m/${id}/manage`);
  await changePlace(page, after);
  // 알릴 사람이 없으면 확인하지 않고 저장한다.
  await expectPath(page, `/m/${id}/manage`);
  await expect(page.getByText(`은평구 ${after}`)).toBeVisible();
  await expect(button(page, "모집 마감하기")).toHaveCount(0);
  const html = await (await page.request.get(`/m/${id}`)).text();
  expect(html).toContain(after);
  expect(html).toMatch(/name="robots" content="noindex/);
});

test("찾기 목록에도 바뀐 장소가 나온다", async ({ page }) => {
  const host = await newHost();
  const [before, after] = [newPlace(), newPlace()];
  // 다른 테스트의 글과 섞여 다음 쪽으로 밀리지 않게 다른 지역에 올린다.
  const id = await host.open({ placeName: before, areaCode: "11650" });
  await host.update(id, { placeName: after });
  const list = await page.request.get("/api/meetups?areaCodes=11650");
  expect(list.ok()).toBe(true);
  const text = await list.text();
  expect(text).toContain(after);
  expect(text).not.toContain(before);
});

const pickLevel = async (page: Page, which: "높은 급수" | "낮은 급수", level: string, slot = 0) => {
  await page.getByRole("button", { name: new RegExp(`^${which} `) }).nth(slot).click();
  await sheet(page).getByRole("button", { name: level, exact: true }).click();
};

test("구간을 둘로 나눠도 높은 급수부터 보이고, 그사이 지워진 구간은 되살리지 않는다", async ({
  page,
}) => {
  const host = await newHost();
  const id = await host.open({
    placeName: newPlace(),
    slots: [{ minSkillLevel: "B", maxSkillLevel: "A", capacity: 2 }],
  });
  await logIn(page, host.id, `/m/${id}/manage`);
  await expect(page.getByText("A~B 0/2명", { exact: true })).toBeVisible();

  // `A~B`를 `B`로 좁히고 `A`를 더한다. 새 구간이 더 높은 급수다.
  await link(page, "모집 글 수정").click();
  await button(page, "다음").click();
  await pickLevel(page, "높은 급수", "B");
  await button(page, "급수 구간 추가").click();
  await pickLevel(page, "높은 급수", "A", 1);
  await pickLevel(page, "낮은 급수", "A", 1);
  await button(page, "다음").click();
  await button(page, "수정하기").click();
  await expectPath(page, `/m/${id}/manage`);
  await expect(page.getByText(/^A 0\/\d명 · B 0\/2명$/)).toBeVisible();

  // 고치는 사이 다른 기기에서 구간을 모두 바꿨다.
  await link(page, "모집 글 수정").click();
  await button(page, "다음").click();
  await page.getByRole("button", { name: "1번째 구간 인원 늘리기" }).click();
  await button(page, "다음").click();
  await host.update(id, { slots: [{ minSkillLevel: "D", maxSkillLevel: "C", capacity: 3 }] });
  await button(page, "수정하기").click();
  await expect(sheet(page)).toContainText("그사이 글이 바뀌었어요");
  await button(page, "확인했어요").click();
  await button(page, "다음").click();
  await expect(page.getByRole("group", { name: /번째 구간$/ })).toHaveCount(1);
  await expect(button(page, "높은 급수 C")).toBeVisible();
});

test("모임 관리를 연 탭에서 수정 주소를 직접 열어도 저장하면 모임 관리로 돌아간다", async ({
  page,
}) => {
  const host = await newHost();
  const [before, after] = [newPlace(), newPlace()];
  const id = await host.open({ placeName: before });
  await logIn(page, host.id, `/m/${id}`);
  await button(page, "모임 관리").click();
  await expect(page.getByText(`은평구 ${before}`)).toBeVisible();
  // 바로 앞의 화면이 다른 문서가 된다. 읽는 중에 옮기면 WebKit이 보던 화면을 다시 열 수 있다.
  await page.waitForLoadState("networkidle");
  await page.goto(`/m/${id}/edit`);
  await place(page).fill(after);
  await button(page, "다음").click();
  await button(page, "다음").click();
  await button(page, "수정하기").click();
  await expectPath(page, `/m/${id}/manage`);
  await expect(page.getByText(`은평구 ${after}`)).toBeVisible();
  // 떠난 뒤 수정 화면이 다시 열리지 않는다.
  await page.waitForLoadState("networkidle");
  await expectPath(page, `/m/${id}/manage`);

  await page.goBack();
  await expectPath(page, `/m/${id}`);
  await expect(page.getByText(`은평구 ${after}`)).toBeVisible();
});

test("답을 놓친 수정에서 일부만 되돌리면 저장됐다고 하지 않고 지금 글을 보여준다", async ({
  page,
}) => {
  const [host, waiting] = await Promise.all([newHost(), guestOf()]);
  const [before, after] = [newPlace(), newPlace()];
  const id = await host.open({ placeName: before });
  // 일시나 장소를 바꾸면 확인하는 글이다.
  await waiting.apply(id);
  await logIn(page, host.id, `/m/${id}/manage`);
  await link(page, "모집 글 수정").click();
  await place(page).fill(after);
  await button(page, "다음").click();
  await button(page, "다음").click();
  await page.getByLabel("한마디").fill("바꾼 한마디");
  await loseAnswer(page, `**/api/meetups/${id}`, "PATCH");
  await button(page, "수정하기").click();
  await sheet(page).getByRole("button", { name: "수정하기" }).click();
  await expect(page.getByText("인터넷 연결을 확인")).toBeVisible();

  await page.goBack();
  await page.goBack();
  await place(page).fill(before);
  await button(page, "다음").click();
  await button(page, "다음").click();
  await button(page, "수정하기").click();
  // 장소를 바꿀지 묻지 않고, 장소가 이미 바뀌었다고 알린다.
  await expect(sheet(page)).toContainText("그사이 글이 바뀌었어요");
  await button(page, "확인했어요").click();
  await expect(place(page)).toHaveValue(after);

  // 지금 글에서 다시 되돌리면 저장된다.
  await changePlaceFrom(page, before);
  await sheet(page).getByRole("button", { name: "수정하기" }).click();
  await expectPath(page, `/m/${id}/manage`);
  await expect(page.getByText(`은평구 ${before}`)).toBeVisible();
});
