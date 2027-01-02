// @vitest-environment node
import { NextRequest } from "next/server";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { GET as startKakao } from "@/app/api/auth/kakao/route";
import { GET as kakaoCallback } from "@/app/api/auth/kakao/callback/route";
import { POST as logout } from "@/app/api/auth/logout/route";
import { POST as refresh } from "@/app/api/auth/refresh/route";
import { POST as signup } from "@/app/api/auth/signup/route";
import { GET as findMeetups, POST as createMeetup } from "@/app/api/meetups/route";
import { GET as getMeetup, PATCH as updateMeetup } from "@/app/api/meetups/[meetupId]/route";
import { POST as approve } from "@/app/api/applications/[applicationId]/approve/route";
import { POST as reject } from "@/app/api/applications/[applicationId]/reject/route";
import { GET as getMyMeetups } from "@/app/api/members/me/meetups/route";
import { GET as getApplicants, POST as apply } from "@/app/api/meetups/[meetupId]/applications/route";
import { DELETE as withdraw } from "@/app/api/meetups/[meetupId]/applications/me/route";
import { POST as cancelMeetup } from "@/app/api/meetups/[meetupId]/cancel/route";
import { POST as closeMeetup } from "@/app/api/meetups/[meetupId]/close/route";
import { GET as getParticipants } from "@/app/api/meetups/[meetupId]/participants/route";
import { DELETE as leave } from "@/app/api/meetups/[meetupId]/participants/me/route";
import { POST as remove } from "@/app/api/participants/[participantId]/remove/route";
import { POST as completeProfile } from "@/app/api/members/me/profile/route";

const SITE = "http://localhost:3000";
const TOKENS = {
  accessToken: "new-access",
  accessTokenExpiresIn: 1800,
  refreshToken: "new-refresh",
  refreshTokenExpiresIn: 2592000,
};
const fetchMock = vi.fn<(url: string | URL, init: RequestInit) => Promise<Response>>();
const reply = (status: number, body: object) => Response.json(body, { status });

function post(path: string, options: { cookie?: string; origin?: string | null } = {}) {
  const headers = new Headers({ host: "localhost:3000" });
  if (options.cookie) headers.set("cookie", options.cookie);
  if (options.origin !== null) headers.set("origin", options.origin ?? SITE);
  return new NextRequest(SITE + path, { method: "POST", headers, body: "{}" });
}

beforeEach(() => {
  vi.stubGlobal("fetch", fetchMock);
  vi.stubEnv("KAKAO_REST_API_KEY", "key");
  vi.stubEnv("KAKAO_CLIENT_SECRET", "secret");
  vi.useFakeTimers({ shouldAdvanceTime: true, advanceTimeDelta: 100 });
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  vi.resetAllMocks();
});

test("새 토큰은 스크립트가 읽을 수 없는 쿠키에만 담고 본문에는 넣지 않는다", async () => {
  fetchMock.mockResolvedValue(reply(200, TOKENS));

  const response = await refresh(post("/api/auth/refresh", { cookie: "refresh_token=old" }));

  expect(await response.text()).not.toContain("new-");
  const cookies = response.headers.getSetCookie();
  expect(cookies).toHaveLength(2);
  for (const cookie of cookies) {
    expect(cookie).toMatch(/HttpOnly/);
    expect(cookie).toMatch(/SameSite=lax/i);
  }
});

test("https 주소에서는 암호화된 연결에만 쿠키를 보낸다", async () => {
  vi.stubEnv("SITE_URL", "https://minton.example");
  fetchMock.mockResolvedValue(reply(200, TOKENS));

  const response = await refresh(post("/api/auth/refresh", { cookie: "refresh_token=old" }));

  for (const cookie of response.headers.getSetCookie()) expect(cookie).toMatch(/Secure/);
});

test("프로필을 마칠 때 받은 접근 토큰도 본문에서 뺀다", async () => {
  fetchMock.mockResolvedValue(
    reply(200, { profile: { nickname: "셔틀콕" }, accessToken: "new-access", accessTokenExpiresIn: 1800 }),
  );

  const response = await completeProfile(
    post("/api/members/me/profile", { cookie: "access_token=old" }),
  );

  expect(await response.json()).toEqual({ nickname: "셔틀콕" });
  expect(response.headers.getSetCookie().join()).toContain("access_token=new-access");
});

test.each([["https://evil.example"], ["http://localhost:4000"], ["null"], [null]])(
  "다른 출처(%s)의 변경 요청은 403이고 api를 부르지 않는다",
  async (origin) => {
    for (const handler of [refresh, logout, signup, completeProfile]) {
      const response = await handler(post("/api", { origin, cookie: "access_token=a; refresh_token=r" }));
      expect(response.status).toBe(403);
    }
    expect(fetchMock).not.toHaveBeenCalled();
  },
);

test("SERVICE_BUSY는 두 번까지 다시 보낸다", async () => {
  fetchMock
    .mockResolvedValueOnce(reply(503, { code: "SERVICE_BUSY", message: "" }))
    .mockResolvedValueOnce(reply(503, { code: "SERVICE_BUSY", message: "" }))
    .mockResolvedValueOnce(reply(200, TOKENS));

  const response = await refresh(post("/api/auth/refresh", { cookie: "refresh_token=old" }));

  expect(response.status).toBe(200);
  expect(fetchMock).toHaveBeenCalledTimes(3);
});

test("SERVICE_BUSY가 아닌 5xx는 다시 보내지 않는다", async () => {
  fetchMock.mockResolvedValue(reply(500, { code: "INTERNAL_ERROR", message: "" }));

  await refresh(post("/api/auth/refresh", { cookie: "refresh_token=old" }));

  expect(fetchMock).toHaveBeenCalledTimes(1);
});

test("갱신이 401일 때만 쿠키를 지운다", async () => {
  const run = async (answer: () => Promise<Response>) => {
    fetchMock.mockImplementation(answer);
    const response = await refresh(post("/api/auth/refresh", { cookie: "refresh_token=old" }));
    return { status: response.status, cookies: response.headers.getSetCookie() };
  };

  const expired = await run(async () => reply(401, { code: "REFRESH_TOKEN_INVALID", message: "" }));
  expect(expired.cookies).toHaveLength(2);
  expect(expired.cookies.every((cookie) => cookie.includes("Max-Age=0"))).toBe(true);

  const busy = await run(async () => reply(503, { code: "SERVICE_BUSY", message: "" }));
  expect(busy).toEqual({ status: 503, cookies: [] });

  const unreachable = await run(async () => Promise.reject(new TypeError()));
  expect(unreachable).toEqual({ status: 502, cookies: [] });
});

test("로그아웃에 실패하면 쿠키를 그대로 둔다", async () => {
  fetchMock.mockRejectedValue(new TypeError());

  const response = await logout(post("/api/auth/logout", { cookie: "access_token=a" }));

  expect(response.status).toBe(502);
  expect(response.headers.getSetCookie()).toEqual([]);
});

test("시작할 때와 `state`가 다르거나 시작한 적이 없으면 로그인되지 않는다", async () => {
  const started = await startKakao(new NextRequest(`${SITE}/api/auth/kakao?from=/me`));
  const cookie = started.headers.getSetCookie()[0].split(";")[0];
  const url = `${SITE}/api/auth/kakao/callback?code=c&state=other`;

  for (const headers of [{ cookie }, undefined]) {
    const response = await kakaoCallback(new NextRequest(url, { headers }));
    expect(response.headers.get("location")).toMatch(/\/login\?error=kakao/);
    expect(response.headers.getSetCookie().join()).not.toContain("access_token");
  }
  expect(fetchMock).not.toHaveBeenCalled();
});

const get = (path: string, cookie = "") =>
  new NextRequest(SITE + path, { headers: { host: "localhost:3000", cookie } });
const sentToken = () =>
  new Headers(fetchMock.mock.lastCall![1].headers).get("authorization");

test("모집 글은 로그인하지 않았으면 비회원으로, 로그인했으면 회원으로 읽는다", async () => {
  fetchMock.mockImplementation(async () => reply(200, { items: [], nextCursor: null }));

  await findMeetups(get("/api/meetups"));
  expect(sentToken()).toBeNull();
  const response = await findMeetups(get("/api/meetups", "access_token=a; refresh_token=r"));
  expect(sentToken()).toBe("Bearer a");
  expect(response.headers.get("cache-control")).toBe("no-store");

  // 접근 토큰만 만료됐으면 비회원으로 보지 않고 브라우저가 갱신하게 한다.
  fetchMock.mockClear();
  expect((await findMeetups(get("/api/meetups", "refresh_token=r"))).status).toBe(401);
  expect(fetchMock).not.toHaveBeenCalled();
});

test("동네를 반복해서 보내고 모르는 검색 값은 넘기지 않는다", async () => {
  fetchMock.mockResolvedValue(reply(200, { items: [], nextCursor: null }));
  await findMeetups(get("/api/meetups?areaCodes=11380&areaCodes=41281&size=50&cursor=a%2Bb"));
  expect(String(fetchMock.mock.lastCall![0])).toMatch(
    /\/api\/v1\/meetups\?areaCodes=11380&areaCodes=41281&cursor=a%2Bb$/,
  );
});

test("번호가 아닌 주소는 api로 넘기지 않는다", async () => {
  for (const meetupId of ["0", "calendar", "../members/me", "1?x=1"]) {
    const context = { params: Promise.resolve({ meetupId }) };
    expect((await getMeetup(get("/api/meetups/x"), context)).status).toBe(404);
  }
  expect(fetchMock).not.toHaveBeenCalled();
});

test("모임 올리기는 다른 사이트에서 부를 수 없다", async () => {
  const cookie = "access_token=a";
  for (const origin of ["https://evil.example", null]) {
    const response = await createMeetup(post("/api/meetups", { cookie, origin }));
    expect(response.status).toBe(403);
  }
  expect(fetchMock).not.toHaveBeenCalled();
});

const meetupOf = (meetupId: string) => ({ params: Promise.resolve({ meetupId }) });
const applicationOf = (applicationId: string) => ({ params: Promise.resolve({ applicationId }) });
const participantOf = (participantId: string) => ({ params: Promise.resolve({ participantId }) });
type Options = Parameters<typeof post>[1];

const CHANGES: [string, (options: Options, id: string) => Promise<Response>, string, string][] = [
  ["신청", (o, id) => apply(post("/", o), meetupOf(id)), "POST", "/meetups/7/applications"],
  ["신청 취소", (o, id) => withdraw(post("/", o), meetupOf(id)), "DELETE", "/meetups/7/applications/me"],
  ["참가 취소", (o, id) => leave(post("/", o), meetupOf(id)), "DELETE", "/meetups/7/participants/me"],
  ["마감", (o, id) => closeMeetup(post("/", o), meetupOf(id)), "POST", "/meetups/7/close"],
  ["모임 취소", (o, id) => cancelMeetup(post("/", o), meetupOf(id)), "POST", "/meetups/7/cancel"],
  ["승인", (o, id) => approve(post("/", o), applicationOf(id)), "POST", "/applications/7/approve"],
  ["거절", (o, id) => reject(post("/", o), applicationOf(id)), "POST", "/applications/7/reject"],
  ["글 수정", (o, id) => updateMeetup(post("/", o), meetupOf(id)), "PATCH", "/meetups/7"],
  ["내보내기", (o, id) => remove(post("/", o), participantOf(id)), "POST", "/participants/7/remove"],
];

test.each(CHANGES)("%s은 이 사이트에서 로그인한 회원만 할 수 있다", async (_, call, method, path) => {
  const cookie = "access_token=a";
  expect((await call({ cookie, origin: "https://evil.example" }, "7")).status).toBe(403);
  expect((await call({}, "7")).status).toBe(401);
  expect((await call({ cookie }, "../7")).status).toBe(404);
  expect(fetchMock).not.toHaveBeenCalled();

  fetchMock.mockResolvedValue(reply(200, { ok: true }));
  const response = await call({ cookie }, "7");
  expect(response.headers.get("cache-control")).toBe("no-store");
  const [url, init] = fetchMock.mock.lastCall!;
  expect(String(url)).toMatch(new RegExp(`/api/v1${path}$`));
  expect(init.method).toBe(method);
  expect(sentToken()).toBe("Bearer a");
});

test("신청자, 참가자, 내 모임은 비회원으로 읽지 않고 저장되지 않게 답한다", async () => {
  const reads = [
    (cookie: string) => getApplicants(get("/", cookie), meetupOf("7")),
    (cookie: string) => getApplicants(get("/?status=APPROVED&page=2", cookie), meetupOf("7")),
    (cookie: string) => getParticipants(get("/?includeCanceled=true", cookie), meetupOf("7")),
    (cookie: string) => getMyMeetups(get("/?when=PAST&role=HOST", cookie)),
  ];
  for (const read of reads) expect((await read("")).status).toBe(401);
  expect(fetchMock).not.toHaveBeenCalled();
  fetchMock.mockImplementation(async () => reply(200, []));
  for (const read of reads) {
    expect((await read("access_token=a")).headers.get("cache-control")).toBe("no-store");
  }
  expect(fetchMock.mock.calls.map(([url]) => String(url).replace(/^.*\/api\/v1/, ""))).toEqual([
    "/meetups/7/applications",
    "/meetups/7/applications?status=APPROVED",
    "/meetups/7/participants?includeCanceled=true",
    "/members/me/meetups?when=PAST",
  ]);
});
