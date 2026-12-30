import { callAsMember, mutation, relay } from "@/server/handler";

/** 닉네임이 Vercel의 접속 기록에 남지 않도록 주소가 아니라 본문으로 받는다. */
export const POST = mutation(async (request, body) => {
  const query = new URLSearchParams({ nickname: String(body.nickname ?? "") });
  return relay(
    await callAsMember(request, "GET", `/api/v1/members/nickname-availability?${query}`),
  );
});
