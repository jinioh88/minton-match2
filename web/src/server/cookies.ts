import "server-only";
import type { NextRequest, NextResponse } from "next/server";
import type { Tokens } from "./api";
import { config } from "./config";

const ACCESS = "access_token";
const REFRESH = "refresh_token";
const SIGNUP = "signup_token";
const LOGIN = "login_request";

// 토큰은 화면을 그릴 때 필요 없으므로 웹 서버의 API로만 보낸다.
const PATH = "/api";

function set(response: NextResponse, name: string, value: string, maxAge: number) {
  response.cookies.set(name, value, {
    httpOnly: true,
    secure: config().secureCookies,
    // 카카오에서 돌아오는 이동에는 보내야 하므로 strict는 쓸 수 없다.
    sameSite: "lax",
    path: PATH,
    maxAge,
  });
}

export function readTokens(request: NextRequest) {
  return {
    access: request.cookies.get(ACCESS)?.value,
    refresh: request.cookies.get(REFRESH)?.value,
  };
}

export function setAccessToken(response: NextResponse, token: string, expiresIn: number) {
  set(response, ACCESS, token, expiresIn);
}

export function setTokens(response: NextResponse, tokens: Tokens) {
  setAccessToken(response, tokens.accessToken, tokens.accessTokenExpiresIn);
  set(response, REFRESH, tokens.refreshToken, tokens.refreshTokenExpiresIn);
}

export function clearTokens(response: NextResponse) {
  set(response, ACCESS, "", 0);
  set(response, REFRESH, "", 0);
}

export function readSignupToken(request: NextRequest) {
  return request.cookies.get(SIGNUP)?.value;
}

export function setSignupToken(response: NextResponse, token: string, expiresIn: number) {
  set(response, SIGNUP, token, expiresIn);
}

export function clearSignupToken(response: NextResponse) {
  set(response, SIGNUP, "", 0);
}

/** 카카오로 보내기 전에 남겨 두고, 돌아왔을 때 우리가 시작한 로그인인지 확인한다. */
export type LoginRequest = { state: string; from: string };

export function setLoginRequest(response: NextResponse, value: LoginRequest) {
  set(response, LOGIN, JSON.stringify(value), 10 * 60);
}

export function readLoginRequest(request: NextRequest): LoginRequest | undefined {
  try {
    const value = JSON.parse(request.cookies.get(LOGIN)?.value ?? "");
    if (typeof value.state === "string" && typeof value.from === "string") return value;
  } catch {
    // 없거나 깨진 쿠키는 시작한 적이 없는 것으로 본다.
  }
}

export function clearLoginRequest(response: NextResponse) {
  set(response, LOGIN, "", 0);
}
