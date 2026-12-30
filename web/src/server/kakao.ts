import "server-only";
import { config } from "./config";

export function authorizeUrl(state: string): string {
  const { kakao } = config();
  const url = new URL("/oauth/authorize", kakao.authBaseUrl);
  url.search = new URLSearchParams({
    response_type: "code",
    client_id: kakao.restApiKey,
    redirect_uri: kakao.redirectUri,
    state,
  }).toString();
  return url.toString();
}

/** 일회용 코드를 카카오 토큰으로 바꾼다. 실패하면 `null`. */
export async function exchangeCode(code: string): Promise<string | null> {
  const { kakao } = config();
  try {
    const response = await fetch(new URL("/oauth/token", kakao.authBaseUrl), {
      method: "POST",
      body: new URLSearchParams({
        grant_type: "authorization_code",
        client_id: kakao.restApiKey,
        client_secret: kakao.clientSecret,
        redirect_uri: kakao.redirectUri,
        code,
      }),
      cache: "no-store",
      signal: AbortSignal.timeout(10_000),
    });
    const body = await response.json();
    if (response.ok && typeof body.access_token === "string") return body.access_token;
    // 설정이 틀렸는지 알 수 있게 카카오의 오류 코드만 남긴다. 코드와 키는 남기지 않는다.
    console.error("카카오 토큰 요청 실패", response.status, String(body.error_code ?? body.error));
  } catch (error) {
    console.error("카카오에 연결하지 못함", error instanceof Error ? error.name : "");
  }
  return null;
}
