import { expect, test } from "@playwright/test";
import { expectPath } from "./helpers";
import { at, change, dateLabel, newHost } from "./meetups";

const DATE = dateLabel(at(7, 10));

test("로그인하지 않고 모집 글을 볼 수 있다", async ({ page }) => {
  const id = await (await newHost()).open();
  const response = await page.goto(`/m/${id}`);
  expect(response!.status()).toBe(200);
  await expect(page.getByRole("heading", { name: `${DATE} 19:00~22:00` })).toBeVisible();
  await expect(page.getByText("은평구 은평다목적체육관", { exact: true })).toBeVisible();
  await expect(page.getByText("개인 · 12,000원 · 성별 무관 · 혼복", { exact: true })).toBeVisible();
  await expect(page.getByRole("heading", { name: "지금 모인 사람 4명" })).toBeVisible();
  await expect(
    page.getByRole("img", { name: "B 1명, C 3명, 빈자리 6개", exact: true }),
  ).toBeVisible();
  await expect(page.getByRole("listitem")).toHaveText([
    "B~C 4명 모집 4자리",
    "D~초심 2명 모집 2자리",
  ]);
  await expect(page.getByText("실내화를 꼭 챙겨 주세요.")).toBeVisible();
  await expect(page.getByRole("button", { name: "신청은 준비 중이에요" })).toBeVisible();
});

test("비회원이 내려받은 내용 어디에도 주최자가 없다", async ({ page }) => {
  const host = await newHost();
  const id = await host.open();
  const received: string[] = [];
  page.on("response", async (response) => {
    if (/html|x-component|json/.test(response.headers()["content-type"] ?? "")) {
      received.push(await response.text().catch(() => ""));
    }
  });
  await page.goto(`/m/${id}`);
  await expect(page.getByRole("button", { name: "신청은 준비 중이에요" })).toBeVisible();
  for (const path of [`/m/${id}`, `/api/meetups/${id}`, "/api/meetups"]) {
    received.push(await (await page.request.get(path)).text());
  }
  received.push(await page.content());
  expect(received.join("")).toContain("은평다목적체육관");
  expect(received.join("")).not.toContain(host.nickname);
  expect(received.join("")).not.toMatch(/nickname|"host"/);
});

test("마감되거나 취소된 글은 상태를 설명한다", async ({ page }) => {
  const host = await newHost();
  const closed = await host.open({
    startAt: at(7, 13),
    endAt: at(7, 16),
    feeWon: null,
    description: "  ",
  });
  const canceled = await host.open({ feeWon: 0 });
  change(closed, "status='CLOSED'");
  change(canceled, "status='CANCELED'");

  await page.goto(`/m/${closed}`);
  await expect(page.getByRole("heading", { name: "모집이 끝났어요" })).toBeVisible();
  await expect(page.getByText(`${DATE} 22:00~다음 날 01:00`)).toBeVisible();
  await expect(page.getByText("참가비 미입력")).toBeVisible();
  await expect(page.getByText("남긴 말이 없어요")).toBeVisible();
  await expect(page.getByRole("button", { name: "모집이 끝났어요" })).toBeVisible();

  await page.goto(`/m/${canceled}`);
  await expect(page.getByRole("heading", { name: "취소된 모임이에요" })).toBeVisible();
  await expect(page.getByText("무료")).toBeVisible();
  await expect(page.getByText("남은 자리")).toBeHidden();
  await expect(page.getByText("실내화")).toBeHidden();
  await page.getByRole("link", { name: "다른 모임 보기" }).click();
  await expectPath(page, "/");
});

test("없는 번호와 잘못된 주소는 404로 안내한다", async ({ page }) => {
  for (const id of ["888888888", "0", "abc", "1e3", "9".repeat(30)]) {
    const response = await page.goto(`/m/${id}`);
    expect(response!.status(), id).toBe(404);
    await expect(page.getByRole("heading", { name: "모임을 찾을 수 없어요" })).toBeVisible();
    await expect(page.getByRole("link", { name: "다른 모임 보기" })).toBeVisible();
  }
});

test("불러오지 못하면 다시 시도할 수 있다", async ({ page }) => {
  // 99로 시작하면 api-proxy가 처음 한 번 500으로 답한다.
  const response = await page.goto(`/m/99${await (await newHost()).open()}`);
  // 검색 엔진이 글이 없어진 것으로 보지 않게 한다.
  expect(response!.status()).toBe(500);
  await expect(page.getByText("모임을 불러오지 못했어요")).toBeVisible();
  await page.getByRole("button", { name: "다시 불러오기" }).click();
  await expect(page.getByText("은평구 은평다목적체육관", { exact: true })).toBeVisible();
});

test("미리보기 값이 처음부터 head에 있다", async ({ request, baseURL }) => {
  const host = await newHost();
  const id = await host.open();
  const canceled = await host.open({ placeName: "취소체육관" });
  change(canceled, "status='CANCELED'");
  const htmlOf = async (id: number) =>
    (await request.get(`/m/${id}`, { headers: { "User-Agent": "some-messenger" } })).text();
  const headOf = (html: string) => html.slice(0, html.indexOf("</head>"));

  const html = await htmlOf(id);
  const head = headOf(html);
  const title = `${DATE} 19:00~22:00 은평구 은평다목적체육관`;
  const description = "B~C, D~초심 모집 · 개인 · 12,000원 · 성별 무관 · 혼복";
  expect(head).toContain(`<title>${title} | 민턴트립</title>`);
  expect(head).toContain(`<meta name="description" content="${description}"/>`);
  expect(head).toContain(`<meta property="og:title" content="${title}"/>`);
  expect(head).toContain(`<meta property="og:description" content="${description}"/>`);
  expect(head).toContain(`<meta property="og:url" content="${baseURL}/m/${id}"/>`);
  expect(head).toContain(`<link rel="canonical" href="${baseURL}/m/${id}"/>`);
  expect(head).not.toContain("자리");
  // 스크립트를 실행하지 않는 검색 엔진도 내용을 읽는다.
  expect(html).toContain("셔틀콕은 준비해 둘게요.");

  expect(headOf(await htmlOf(canceled))).toContain(
    `<meta property="og:title" content="[취소] ${DATE} 19:00~22:00 은평구 취소체육관"/>`,
  );
});

test("모집 중인 글만 검색에 나온다", async ({ request, baseURL }) => {
  const host = await newHost();
  const [open, closed, canceled, started] = await Promise.all(
    [7, 8, 9, 10].map((days) => host.open({ startAt: at(days, 10), endAt: at(days, 13) })),
  );
  change(closed, "status='CLOSED'");
  change(canceled, "status='CANCELED'");
  change(started, "started");

  const get = async (path: string) => (await request.get(path)).text();
  for (const path of ["/", `/m/${open}`]) {
    const html = await get(path);
    expect(html, path).toContain('<meta name="robots" content="index, follow"/>');
    expect(html, path).not.toContain("noindex");
  }
  const hidden = [closed, canceled, started].map((id) => `/m/${id}`);
  hidden.push("/meetups/new", "/login", "/signup/terms", "/signup/profile", "/me", "/me/edit");
  for (const path of [...hidden, "/my-meetups", "/chat", "/design-tokens"]) {
    expect(await get(path), path).toContain('<meta name="robots" content="noindex, nofollow"/>');
  }

  // 조건이 붙은 주소는 검색 결과에 따로 나오지 않는다.
  expect(await get("/?area=11380&mine=1")).toContain(`<link rel="canonical" href="${baseURL}"/>`);

  const robots = await get("/robots.txt");
  expect(robots).toContain(`Sitemap: ${baseURL}/sitemap.xml`);
  expect(robots.match(/Disallow: .*/g)).toEqual(["Disallow: /api/"]);

  const sitemap = await request.get("/sitemap.xml");
  expect(sitemap.headers()["content-type"]).toContain("application/xml");
  const urls = [...(await sitemap.text()).matchAll(/<loc>(.*?)<\/loc>/g)].map(([, url]) => url);
  expect(urls).toContain(`${baseURL}/m/${open}`);
  for (const id of [closed, canceled, started]) expect(urls).not.toContain(`${baseURL}/m/${id}`);
});

test("사람과 자리가 많고 글자가 길어도 너비 320에서 넘치지 않는다", async ({ page }) => {
  const levels = ["BEGINNER", "D", "C", "B", "A", "S"];
  const id = await (await newHost()).open({
    areaCode: "41281",
    placeName: "가".repeat(30),
    slots: [
      { minSkillLevel: "BEGINNER", maxSkillLevel: "D", capacity: 20 },
      { minSkillLevel: "C", maxSkillLevel: "S", capacity: 20 },
    ],
    reservedMembers: levels.map((skillLevel) => ({ skillLevel, count: 7 })),
    matchTypes: ["MENS_DOUBLES", "WOMENS_DOUBLES", "MIXED_DOUBLES", "SINGLES"],
    description: `https://example.com/${"a".repeat(200)}`,
  });
  await page.setViewportSize({ width: 320, height: 640 });
  for (const path of [id, 888888888]) {
    await page.goto(`/m/${path}`);
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(width, `${path}`).toBeLessThanOrEqual(320);
  }
  await page.goto(`/m/${id}`);
  await expect(
    page.getByRole("img", {
      name: "S 7명, A 7명, B 8명, C 7명, D 7명, 초심 7명, 빈자리 40개",
      exact: true,
    }),
  ).toBeVisible();
});
