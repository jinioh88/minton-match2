import { clearDrafts } from "./drafts";

/** 요청이 실패했다. `message`는 화면에 그대로 보여줄 수 있다. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly fields: Record<string, string> = {},
    /** 오류와 함께 온 모집 글 번호. 같은 글이 이미 있을 때 온다. */
    readonly meetupId?: number,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

export function errorMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : "잠시 후 다시 시도해 주세요";
}

const LOCK = "auth";
const LOGGED_OUT_CODES = ["NOT_LOGGED_IN", "UNAUTHORIZED", "REFRESH_TOKEN_INVALID"];

let queue: Promise<unknown> = Promise.resolve();

/** 같은 브라우저의 모든 탭에서 한 번에 하나만 실행한다. */
function exclusive<T>(run: () => Promise<T>): Promise<T> {
  if (navigator.locks) return navigator.locks.request(LOCK, run) as Promise<T>;
  // 오래된 브라우저에서는 이 탭 안에서만 차례를 지킨다.
  const next = queue.then(run, run);
  queue = next.catch(() => {});
  return next;
}

const listeners = new Set<() => void>();

/** 로그인이 끝난 것을 알게 됐을 때 부른다. */
export function onLoggedOut(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

type Method = "GET" | "POST" | "PATCH" | "DELETE";

async function send(method: Method, path: string, body?: unknown): Promise<unknown> {
  let response: Response;
  let text: string;
  try {
    response = await fetch(path, {
      method,
      headers: body === undefined ? undefined : { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
      cache: "no-store",
      // 갱신하는 중에 화면을 닫아도 새 토큰을 받을 수 있게 한다.
      keepalive: path === "/api/auth/refresh",
    });
    text = await response.text();
  } catch {
    throw new ApiError(0, "NETWORK", "인터넷 연결을 확인하고 다시 시도해 주세요");
  }
  let data: unknown = null;
  try {
    if (text !== "") data = JSON.parse(text);
  } catch {
    throw new ApiError(response.status, "UNKNOWN", "잠시 후 다시 시도해 주세요");
  }
  if (response.ok) return data;
  const error = (data ?? {}) as {
    code?: string;
    message?: string;
    fields?: { field: string; message: string }[];
    meetupId?: number;
  };
  throw new ApiError(
    response.status,
    error.code ?? "UNKNOWN",
    error.message ?? "잠시 후 다시 시도해 주세요",
    Object.fromEntries((error.fields ?? []).map(({ field, message }) => [field, message])),
    error.meetupId,
  );
}

const isExpired = (error: unknown) =>
  error instanceof ApiError && error.status === 401 && error.code === "UNAUTHORIZED";

/** 차례를 잡은 뒤에 부른다. 먼저 다시 보내 보고, 그래도 만료면 갱신한다. */
async function sendWithRefresh(method: Method, path: string, body?: unknown): Promise<unknown> {
  try {
    // 기다리는 동안 다른 탭이 갱신했으면 여기서 끝난다.
    return await send(method, path, body);
  } catch (error) {
    if (!isExpired(error)) throw error;
  }
  await send("POST", "/api/auth/refresh");
  return send(method, path, body);
}

async function notifyLoggedOut<T>(run: () => Promise<T>): Promise<T> {
  try {
    return await run();
  } catch (error) {
    if (
      error instanceof ApiError &&
      error.status === 401 &&
      LOGGED_OUT_CODES.includes(error.code)
    ) {
      listeners.forEach((listener) => listener());
    }
    throw error;
  }
}

/** 웹 서버를 부른다. 접근 토큰이 만료됐으면 갱신한 뒤 다시 보낸다. */
export function request<T>(method: Method, path: string, body?: unknown): Promise<T> {
  return notifyLoggedOut(async () => {
    try {
      return (await send(method, path, body)) as T;
    } catch (error) {
      if (!isExpired(error)) throw error;
    }
    return (await exclusive(() => sendWithRefresh(method, path, body))) as T;
  });
}

/** 누구나 볼 수 있는 것을 읽는다. 로그인이 끝났으면 비회원으로 다시 읽는다. */
export async function requestAsViewer<T>(path: string): Promise<T> {
  try {
    return await request<T>("GET", path);
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 401)) throw error;
    return request<T>("GET", path);
  }
}

/** 회원 상태가 바뀐 접근 토큰을 새로 받는다. */
export function refreshTokens(): Promise<unknown> {
  return notifyLoggedOut(() => exclusive(() => send("POST", "/api/auth/refresh")));
}

/** 갱신과 겹치면 로그아웃한 뒤에 토큰이 되살아날 수 있어 같은 차례를 쓴다. */
export async function logout(): Promise<void> {
  try {
    await exclusive(() => sendWithRefresh("POST", "/api/auth/logout"));
  } catch (error) {
    // 이미 끝난 로그인이면 로그아웃된 것과 같다.
    if (!(error instanceof ApiError && error.status === 401)) throw error;
  }
  clearDrafts();
  listeners.forEach((listener) => listener());
}
