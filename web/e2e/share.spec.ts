import { randomInt } from "node:crypto";
import { expect, test } from "@playwright/test";
import { signUp } from "./helpers";

const REASON = { open: "신청은 준비 중이에요", closed: "모집이 끝났어요" };

test("로그인하지 않고 모집 글을 볼 수 있다", async ({ page }) => {
  const response = await page.goto("/m/1");
  expect(response!.status()).toBe(200);
  await expect(page.getByRole("heading", { name: "수 01/06 19:00~22:00" })).toBeVisible();
  await expect(page.getByText("은평구 은평다목적체육관", { exact: true })).toBeVisible();
  await expect(page.getByText("개인 · 12,000원 · 성별 무관 · 혼복", { exact: true })).toBeVisible();
  await expect(page.getByRole("heading", { name: "지금 모인 사람 4명" })).toBeVisible();
  await expect(page.getByRole("img", { name: "B 1명, C 3명, 빈자리 2개", exact: true })).toBeVisible();
  await expect(page.getByRole("listitem")).toHaveText(["B~C 4명 모집 2자리", "D~초심 2명 모집 마감"]);
  await expect(page.getByText("실내화를 꼭 챙겨 주세요.")).toBeVisible();
  await expect(page.getByRole("button", { name: "신청하기" })).toHaveAccessibleDescription(REASON.open);
});

test("내려받은 내용 어디에도 주최자와 신청자가 없고, 로그인해도 같다", async ({ page }) => {
  await signUp(page);
  const received: string[] = [];
  page.on("response", async (response) => {
    if (/html|x-component|json/.test(response.headers()["content-type"] ?? "")) {
      received.push(await response.text().catch(() => ""));
    }
  });
  for (const id of [1, 2, 3]) {
    await page.goto(`/m/${id}`);
    await expect(page.getByRole("button", { name: "신청하기" })).toBeVisible();
    received.push(await (await page.request.get(`/m/${id}`)).text(), await page.content());
  }
  expect(received.join("")).toContain("은평다목적체육관");
  expect(received.join("")).not.toMatch(/숨길|nickname|applicants|"host"/);
});

test("마감되거나 취소된 글은 상태를 설명한다", async ({ page }) => {
  await page.goto("/m/2");
  await expect(page.getByRole("heading", { name: "모집이 끝났어요" })).toBeVisible();
  await expect(page.getByText("수 01/06 22:00~다음 날 01:00")).toBeVisible();
  await expect(page.getByText("참가비 미입력")).toBeVisible();
  await expect(page.getByText("남긴 말이 없어요")).toBeVisible();
  await expect(page.getByRole("button", { name: "신청하기" })).toHaveAccessibleDescription(REASON.closed);

  await page.goto("/m/3");
  await expect(page.getByRole("heading", { name: "취소된 모임이에요" })).toBeVisible();
  await expect(page.getByText("무료")).toBeVisible();
  await expect(page.getByText("남은 자리")).toBeHidden();
  await expect(page.getByText("실내화")).toBeHidden();
});

test("없는 번호와 잘못된 주소는 404로 안내한다", async ({ page }) => {
  for (const id of ["404", "0", "abc", "1e3", "9".repeat(30)]) {
    const response = await page.goto(`/m/${id}`);
    expect(response!.status(), id).toBe(404);
    await expect(page.getByRole("heading", { name: "모임을 찾을 수 없어요" })).toBeVisible();
  }
});

test("불러오지 못하면 다시 시도할 수 있다", async ({ page }) => {
  const response = await page.goto(`/m/99${randomInt(1e12)}`);
  // 검색 엔진이 글이 없어진 것으로 보지 않게 한다.
  expect(response!.status()).toBe(500);
  await expect(page.getByText("모임을 불러오지 못했어요")).toBeVisible();
  await page.getByRole("button", { name: "다시 불러오기" }).click();
  await expect(page.getByText("은평구 은평다목적체육관", { exact: true })).toBeVisible();
});

const NOINDEX = '<meta name="robots" content="noindex, nofollow"/>';

test("미리보기 값이 처음부터 head에 있다", async ({ request, baseURL }) => {
  const htmlOf = async (id: number) =>
    (await request.get(`/m/${id}`, { headers: { "User-Agent": "some-messenger" } })).text();
  const headOf = (html: string) => html.slice(0, html.indexOf("</head>"));

  const html = await htmlOf(1);
  const open = headOf(html);
  const title = "수 01/06 19:00~22:00 은평구 은평다목적체육관";
  const description = "B~C, D~초심 모집 · 개인 · 12,000원 · 성별 무관 · 혼복";
  expect(open).toContain(`<title>${title} | 민턴트립</title>`);
  expect(open).toContain(`<meta name="description" content="${description}"/>`);
  expect(open).toContain(`<meta property="og:title" content="${title}"/>`);
  expect(open).toContain(`<meta property="og:description" content="${description}"/>`);
  expect(open).toContain(`<meta property="og:url" content="${baseURL}/m/1"/>`);
  expect(open).toContain(`<link rel="canonical" href="${baseURL}/m/1"/>`);
  expect(open).not.toContain("자리");
  // 스크립트를 실행하지 않는 검색 엔진도 내용을 읽는다.
  expect(html).toContain("셔틀콕은 준비해 둘게요.");

  expect(headOf(await htmlOf(3))).toContain(`<meta property="og:title" content="[취소] ${title}"/>`);
});

test("모집 중인 글만 검색에 나온다", async ({ request, baseURL }) => {
  const get = async (path: string) => (await request.get(path)).text();
  for (const path of ["/", "/m/1", "/m/4"]) {
    const html = await get(path);
    expect(html, path).toContain('<meta name="robots" content="index, follow"/>');
    expect(html, path).not.toContain("noindex");
  }
  // 마감, 취소, 시작 시각이 지난 글과 회원 화면
  const hidden = ["/m/2", "/m/3", "/m/5", "/login", "/signup/terms", "/signup/profile", "/me"];
  for (const path of [...hidden, "/me/edit", "/my-meetups", "/chat", "/design-tokens"]) {
    expect(await get(path), path).toContain(NOINDEX);
  }

  const robots = await get("/robots.txt");
  expect(robots).toContain(`Sitemap: ${baseURL}/sitemap.xml`);
  expect(robots.match(/Disallow: .*/g)).toEqual(["Disallow: /api/"]);

  const sitemap = await request.get("/sitemap.xml");
  expect(sitemap.headers()["content-type"]).toContain("application/xml");
  const urls = [...(await sitemap.text()).matchAll(/<loc>(.*?)<\/loc>/g)].map(([, url]) => url);
  expect(urls).toEqual([`${baseURL}/m/1`, `${baseURL}/m/4`]);
});

test("너비 320에서 넘치지 않는다", async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  for (const id of [1, 3, 4, 404]) {
    await page.goto(`/m/${id}`);
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(width, `${id}`).toBeLessThanOrEqual(320);
  }
  await page.goto("/m/4");
  await expect(
    page.getByRole("img", { name: "S 7명, A 7명, B 7명, C 7명, D 7명, 초심 7명, 빈자리 23개" }),
  ).toBeVisible();
});
