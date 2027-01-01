import type { NextRequest } from "next/server";
import { callAsMember, callAsViewer, mutation, pickQuery, relay } from "@/server/handler";

const PATH = "/api/v1/meetups";
const QUERY = [
  "areaCodes",
  "dateFrom",
  "dateTo",
  "skillLevels",
  "type",
  "beginnerWelcome",
  "onlyForMe",
  "cursor",
];

export async function GET(request: NextRequest) {
  return relay(await callAsViewer(request, PATH + pickQuery(request, QUERY)));
}

export const POST = mutation(async (request, body) =>
  relay(await callAsMember(request, "POST", PATH, body)),
);
