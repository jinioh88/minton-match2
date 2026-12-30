import { callApi, errorBody, type Tokens } from "@/server/api";
import { clearTokens, readTokens, setTokens } from "@/server/cookies";
import { json, mutation, relay } from "@/server/handler";

/** 토큰을 새로 받는다. 브라우저가 한 번에 하나만 부른다(`src/lib/api-client.ts`). */
export const POST = mutation(async (request) => {
  const { refresh } = readTokens(request);
  if (!refresh) return json(401, errorBody("NOT_LOGGED_IN", "로그인이 필요해요"));

  const result = await callApi("POST", "/api/v1/auth/token", { body: { refreshToken: refresh } });
  if (result.status === 200) {
    const response = json(200, {});
    setTokens(response, result.body as Tokens);
    return response;
  }
  const response = relay(result);
  // 만료된 것이 분명할 때만 지운다. 503이나 연결 오류로는 로그아웃시키지 않는다.
  if (result.status === 401) clearTokens(response);
  return response;
});
