import type { NextRequest } from "next/server";
import { callAsViewer, pickQuery, relay } from "@/server/handler";

const QUERY = ["areaCodes", "skillLevels", "type", "beginnerWelcome", "onlyForMe"];

/** 모임이 있는 날. */
export async function GET(request: NextRequest) {
  return relay(await callAsViewer(request, `/api/v1/meetups/calendar${pickQuery(request, QUERY)}`));
}
