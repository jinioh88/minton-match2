import type { NextRequest } from "next/server";
import { callAsViewer, isId, notFound, relay } from "@/server/handler";
import { changeOfMeetup } from "@/server/meetup-api";

type Context = { params: Promise<{ meetupId: string }> };

export async function GET(request: NextRequest, { params }: Context) {
  const { meetupId } = await params;
  if (!isId(meetupId)) return notFound("MEETUP_NOT_FOUND", "모임을 찾을 수 없어요");
  return relay(await callAsViewer(request, `/api/v1/meetups/${meetupId}`));
}

export const PATCH = changeOfMeetup("PATCH", "", (body) => body);
