import { type NextRequest, NextResponse } from "next/server";
import { safePath, withFrom } from "@/lib/safe-path";
import { callApi, type LoginResult } from "@/server/api";
import { config } from "@/server/config";
import {
  clearLoginRequest,
  clearSignupToken,
  readLoginRequest,
  setSignupToken,
  setTokens,
} from "@/server/cookies";
import { exchangeCode } from "@/server/kakao";

type SignupRequired = {
  result: "SIGNUP_REQUIRED";
  signupToken: string;
  signupTokenExpiresIn: number;
};

/** 카카오에서 돌아온다. */
export async function GET(request: NextRequest) {
  const params = request.nextUrl.searchParams;
  const started = readLoginRequest(request);
  const from = safePath(started?.from);

  const go = (path: string) => {
    const response = NextResponse.redirect(new URL(path, config().siteUrl));
    response.headers.set("Cache-Control", "no-store");
    clearLoginRequest(response);
    return response;
  };
  const fail = () => {
    const query = new URLSearchParams({ error: "kakao" });
    if (from !== "/") query.set("from", from);
    return go(`/login?${query}`);
  };

  if (!started || params.get("state") !== started.state) return fail();
  // 카카오 화면에서 취소했다. 오류로 보여주지 않는다.
  if (params.get("error") === "access_denied") return go(withFrom("/login", from));
  const code = params.get("code");
  const kakaoToken = code && (await exchangeCode(code));
  if (!kakaoToken) return fail();

  const { status, body } = await callApi("POST", "/api/v1/auth/social-login", {
    body: { provider: "KAKAO", providerAccessToken: kakaoToken },
  });
  if (status !== 200) return fail();

  const result = body as LoginResult | SignupRequired;
  if (result.result === "SIGNUP_REQUIRED") {
    const response = go(withFrom("/signup/terms", from));
    setSignupToken(response, result.signupToken, result.signupTokenExpiresIn);
    return response;
  }
  const response = go(
    result.member.status === "ACTIVE" ? from : withFrom("/signup/profile", from),
  );
  clearSignupToken(response);
  setTokens(response, result.tokens);
  return response;
}
