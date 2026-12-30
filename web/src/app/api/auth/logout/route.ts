import { clearTokens } from "@/server/cookies";
import { callAsMember, mutation, relay } from "@/server/handler";

/** 모든 기기에서 로그아웃한다. 실패하면 로그인 상태를 그대로 둔다. */
export const POST = mutation(async (request) => {
  const result = await callAsMember(request, "POST", "/api/v1/auth/logout");
  const response = relay(result);
  if (result.status === 204) clearTokens(response);
  return response;
});
