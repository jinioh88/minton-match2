import type { NextRequest } from "next/server";
import { callAsMember, pickQuery, relay } from "@/server/handler";

export async function GET(request: NextRequest) {
  const query = pickQuery(request, ["when", "cursor"]);
  return relay(await callAsMember(request, "GET", `/api/v1/members/me/meetups${query}`));
}
