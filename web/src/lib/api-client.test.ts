import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { ApiError, logout, onLoggedOut, request, requestAsViewer } from "./api-client";

const fetchMock = vi.fn<(path: string, init: RequestInit) => Promise<Response>>();
const loggedOut = vi.fn();
let stop: () => void;

const reply = (status: number, body?: object) =>
  new Response(body && JSON.stringify(body), { status });
const refreshCalls = () => fetchMock.mock.calls.filter(([path]) => path.endsWith("/refresh"));

/** 갱신하기 전에는 만료된 토큰으로 답하는 웹 서버. */
function expiredServer(refreshReply: () => Response) {
  let expired = true;
  fetchMock.mockImplementation(async (path) => {
    await new Promise((resolve) => setTimeout(resolve, 5));
    if (path.endsWith("/refresh")) {
      const response = refreshReply();
      if (response.ok) expired = false;
      return response;
    }
    return expired ? reply(401, { code: "UNAUTHORIZED", message: "" }) : reply(200, { path });
  });
}

beforeEach(() => {
  vi.stubGlobal("fetch", fetchMock);
  stop = onLoggedOut(loggedOut);
});

afterEach(() => {
  stop();
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

test("동시에 만료된 요청들이 갱신 한 번으로 모두 성공한다", async () => {
  expiredServer(() => reply(200, {}));

  const results = await Promise.all(["/a", "/b", "/c"].map((path) => request("GET", path)));

  expect(results).toEqual([{ path: "/a" }, { path: "/b" }, { path: "/c" }]);
  expect(refreshCalls()).toHaveLength(1);
  expect(loggedOut).not.toHaveBeenCalled();
});

test("갱신 토큰이 만료되면 로그아웃된다", async () => {
  expiredServer(() => reply(401, { code: "REFRESH_TOKEN_INVALID", message: "" }));

  await expect(request("GET", "/a")).rejects.toMatchObject({ status: 401 });
  expect(loggedOut).toHaveBeenCalled();
});

test.each([
  ["서버가 붐비면", () => reply(503, { code: "SERVICE_BUSY", message: "" })],
  ["서버에 닿지 못하면", () => reply(502, { code: "API_UNREACHABLE", message: "" })],
])("%s 로그아웃시키지 않는다", async (_, refreshReply) => {
  expiredServer(refreshReply);

  await expect(request("GET", "/a")).rejects.toBeInstanceOf(ApiError);
  expect(loggedOut).not.toHaveBeenCalled();
});

test("인터넷이 끊기면 이유를 알리고 로그아웃시키지 않는다", async () => {
  fetchMock.mockRejectedValue(new TypeError());

  await expect(request("GET", "/a")).rejects.toMatchObject({ code: "NETWORK" });
  expect(loggedOut).not.toHaveBeenCalled();
});

test("비회원이면 갱신하지 않는다", async () => {
  fetchMock.mockImplementation(async () => reply(401, { code: "NOT_LOGGED_IN", message: "" }));

  await expect(request("GET", "/a")).rejects.toMatchObject({ code: "NOT_LOGGED_IN" });
  expect(fetchMock).toHaveBeenCalledTimes(1);
});

test("로그아웃에 실패하면 로그인 상태를 유지한다", async () => {
  fetchMock.mockImplementation(async () => reply(502, { code: "API_UNREACHABLE", message: "" }));

  await expect(logout()).rejects.toBeInstanceOf(ApiError);
  expect(loggedOut).not.toHaveBeenCalled();
});

test("이미 끝난 로그인은 로그아웃된 것으로 본다", async () => {
  expiredServer(() => reply(401, { code: "REFRESH_TOKEN_INVALID", message: "" }));

  await logout();
  expect(loggedOut).toHaveBeenCalled();
});

test("누구나 보는 내용은 로그인이 끝났으면 비회원으로 다시 읽는다", async () => {
  let loggedIn = true;
  fetchMock.mockImplementation(async (path) => {
    if (path.endsWith("/refresh")) {
      loggedIn = false;
      return reply(401, { code: "REFRESH_TOKEN_INVALID", message: "" });
    }
    return loggedIn ? reply(401, { code: "UNAUTHORIZED", message: "" }) : reply(200, { path });
  });

  expect(await requestAsViewer("/a")).toEqual({ path: "/a" });
  expect(loggedOut).toHaveBeenCalled();
});
