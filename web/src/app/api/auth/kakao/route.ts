import { randomBytes } from "node:crypto";
import { type NextRequest, NextResponse } from "next/server";
import { safePath } from "@/lib/safe-path";
import { config, loginEnabled } from "@/server/config";
import { setLoginRequest } from "@/server/cookies";
import { authorizeUrl } from "@/server/kakao";

/** 카카오 로그인 페이지로 보낸다. */
export async function GET(request: NextRequest) {
  if (!loginEnabled()) return NextResponse.redirect(new URL("/login", config().siteUrl));
  const state = randomBytes(24).toString("base64url");
  const response = NextResponse.redirect(authorizeUrl(state));
  response.headers.set("Cache-Control", "no-store");
  setLoginRequest(response, { state, from: safePath(request.nextUrl.searchParams.get("from")) });
  return response;
}
