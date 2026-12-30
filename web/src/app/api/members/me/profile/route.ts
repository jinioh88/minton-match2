import { setAccessToken } from "@/server/cookies";
import { callAsMember, json, mutation, relay } from "@/server/handler";

const PATH = "/api/v1/members/me/profile";

type SignupCompleted = {
  profile: unknown;
  accessToken: string;
  accessTokenExpiresIn: number;
};

/** 프로필을 입력해 가입을 마친다. 함께 온 접근 토큰에는 바뀐 회원 상태가 들어 있다. */
export const POST = mutation(async (request, body) => {
  const result = await callAsMember(request, "POST", PATH, body);
  if (result.status !== 200) return relay(result);
  const { profile, accessToken, accessTokenExpiresIn } = result.body as SignupCompleted;
  const response = json(200, profile);
  setAccessToken(response, accessToken, accessTokenExpiresIn);
  return response;
});

export const PATCH = mutation(async (request, body) =>
  relay(await callAsMember(request, "PATCH", PATH, body)),
);
