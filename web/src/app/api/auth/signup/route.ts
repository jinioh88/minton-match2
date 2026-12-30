import { callApi, errorBody, type LoginResult } from "@/server/api";
import { config } from "@/server/config";
import { clearSignupToken, readSignupToken, setTokens } from "@/server/cookies";
import { json, mutation, relay } from "@/server/handler";

/** 약관에 동의하고 회원을 만든다. */
export const POST = mutation(async (request, body) => {
  const signupToken = readSignupToken(request);
  if (!signupToken) {
    return json(
      401,
      errorBody("SIGNUP_TOKEN_INVALID", "가입 시간이 지났어요. 처음부터 다시 해 주세요"),
    );
  }
  const result = await callApi("POST", "/api/v1/auth/signup", {
    body: {
      signupToken,
      ageConfirmed: body.ageConfirmed === true,
      agreedTerms:
        body.termsAgreed === true
          ? [{ type: "TERMS_OF_SERVICE", version: config().termsVersion }]
          : [],
    },
  });
  if (result.status !== 201) return relay(result);

  // 토큰은 쿠키에만 담고 본문으로는 보내지 않는다.
  const response = json(201, {});
  setTokens(response, (result.body as LoginResult).tokens);
  clearSignupToken(response);
  return response;
});
