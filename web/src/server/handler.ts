import "server-only";
import { type NextRequest, NextResponse } from "next/server";
import { type ApiResult, callApi, errorBody } from "./api";
import { readTokens } from "./cookies";

export function json(status: number, body: unknown): NextResponse {
  const headers = { "Cache-Control": "no-store" };
  return body === null
    ? new NextResponse(null, { status: status === 200 ? 204 : status, headers })
    : NextResponse.json(body, { status, headers });
}

export const relay = ({ status, body }: ApiResult) => json(status, body);

/** 다른 사이트가 이용자의 쿠키로 보낸 변경 요청을 막는다. */
function isSameOrigin(request: NextRequest): boolean {
  const origin = request.headers.get("origin");
  const host = request.headers.get("x-forwarded-host") ?? request.headers.get("host");
  try {
    return origin !== null && new URL(origin).host === host;
  } catch {
    return false;
  }
}

/** 값을 바꾸는 요청. 본문은 JSON 객체여야 한다. */
export function mutation<Context = unknown>(
  handle: (
    request: NextRequest,
    body: Record<string, unknown>,
    context: Context,
  ) => Promise<NextResponse>,
) {
  return async (request: NextRequest, context?: Context) => {
    if (!isSameOrigin(request)) {
      return json(403, errorBody("FORBIDDEN_ORIGIN", "이 페이지에서는 할 수 없어요"));
    }
    const text = await request.text();
    let body: unknown = {};
    try {
      if (text !== "") body = JSON.parse(text);
    } catch {
      body = null;
    }
    if (typeof body !== "object" || body === null || Array.isArray(body)) {
      return json(400, errorBody("INVALID_REQUEST", "입력한 내용을 다시 확인해 주세요"));
    }
    return handle(request, body as Record<string, unknown>, context as Context);
  };
}

/**
 * 회원의 토큰으로 api를 부른다. 토큰은 여기서 갱신하지 않는다.
 * 여러 탭이 함께 갱신하면 갱신 토큰이 버려지므로, 브라우저가 차례를 정해 갱신을 부른다.
 */
export async function callAsMember(
  request: NextRequest,
  method: string,
  path: string,
  body?: unknown,
): Promise<ApiResult> {
  const { access, refresh } = readTokens(request);
  if (!access) {
    return {
      status: 401,
      body: refresh
        ? errorBody("UNAUTHORIZED", "로그인이 필요해요")
        : errorBody("NOT_LOGGED_IN", "로그인이 필요해요"),
    };
  }
  return callApi(method, path, { token: access, body });
}

/**
 * 누구나 볼 수 있는 것을 읽는다. 로그인했으면 회원으로, 아니면 비회원으로 부른다.
 * 접근 토큰만 만료됐으면 401로 답해 브라우저가 갱신하게 한다.
 */
export async function callAsViewer(request: NextRequest, path: string): Promise<ApiResult> {
  const { access, refresh } = readTokens(request);
  return access || refresh ? callAsMember(request, "GET", path) : callApi("GET", path);
}

/** 정해 둔 이름의 검색 값만 넘긴다. 같은 이름이 여러 번 있으면 모두 넘긴다. */
export function pickQuery(request: NextRequest, names: string[]): string {
  const picked = new URLSearchParams();
  for (const name of names) {
    for (const value of request.nextUrl.searchParams.getAll(name)) picked.append(name, value);
  }
  return picked.size > 0 ? `?${picked}` : "";
}

/** 주소에 넣을 번호. 숫자가 아니면 api의 다른 주소를 부를 수 있으므로 막는다. */
export const isId = (value: string) => /^[1-9]\d{0,17}$/.test(value);

export const notFound = (code: string, message: string) => json(404, errorBody(code, message));
