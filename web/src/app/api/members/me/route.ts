import type { NextRequest } from "next/server";
import { callAsMember, relay } from "@/server/handler";

export async function GET(request: NextRequest) {
  return relay(await callAsMember(request, "GET", "/api/v1/members/me"));
}
