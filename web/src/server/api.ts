import "server-only";
import { config } from "./config";

const BUSY_RETRY_DELAYS = [300, 1000];
const TIMEOUT = 15_000;

export type ApiResult = { status: number; body: unknown };

export type Tokens = {
  accessToken: string;
  accessTokenExpiresIn: number;
  refreshToken: string;
  refreshTokenExpiresIn: number;
};

export type LoginResult = {
  result: "LOGIN";
  member: { status: "PROFILE_REQUIRED" | "ACTIVE" };
  tokens: Tokens;
};

export function errorBody(code: string, message: string) {
  return { code, message };
}

export function errorCode(body: unknown): string | undefined {
  if (typeof body !== "object" || body === null || !("code" in body)) return;
  return typeof body.code === "string" ? body.code : undefined;
}

type Options = { token?: string; body?: unknown };

/**
 * api를 부른다. 서버가 몰려 처리하지 못했으면(`SERVICE_BUSY`) 두 번까지 다시 보낸다.
 * api에 닿지 못하면 502다. 토큰과 회원 정보가 있으므로 요청과 응답을 로그에 남기지 않는다.
 */
export async function callApi(
  method: string,
  path: string,
  options: Options = {},
): Promise<ApiResult> {
  for (const delay of BUSY_RETRY_DELAYS) {
    const result = await callOnce(method, path, options);
    if (errorCode(result.body) !== "SERVICE_BUSY") return result;
    await new Promise((resolve) => setTimeout(resolve, delay));
  }
  return callOnce(method, path, options);
}

async function callOnce(
  method: string,
  path: string,
  { token, body }: Options,
): Promise<ApiResult> {
  const headers = new Headers({ Accept: "application/json" });
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (body !== undefined) headers.set("Content-Type", "application/json");
  let response: Response;
  let text: string;
  try {
    response = await fetch(config().apiBaseUrl + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      cache: "no-store",
      signal: AbortSignal.timeout(TIMEOUT),
    });
    text = await response.text();
  } catch {
    return {
      status: 502,
      body: errorBody("API_UNREACHABLE", "서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요"),
    };
  }
  if (text === "") return { status: response.status, body: null };
  try {
    return { status: response.status, body: JSON.parse(text) };
  } catch {
    return {
      status: response.ok ? 502 : response.status,
      body: errorBody("UNKNOWN", "잠시 후 다시 시도해 주세요"),
    };
  }
}
