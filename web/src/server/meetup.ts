import "server-only";
import { cache } from "react";
import {
  isOpen,
  type MeetupResponse,
  type PublicMeetup,
  toPublicMeetup,
} from "@/features/meetup/meetup";
import { callApi } from "./api";
import { isId } from "./handler";

export type MeetupResult =
  | { kind: "found"; meetup: PublicMeetup }
  | { kind: "notFound" }
  | { kind: "error" };

/**
 * 공유 페이지의 모집 글. 누가 열어도 같은 내용이 나오도록 토큰을 보내지 않는다.
 * 화면과 미리보기가 함께 부르므로 요청 하나에 한 번만 읽는다.
 */
export const getPublicMeetup = cache(async (id: string): Promise<MeetupResult> => {
  if (!isId(id)) return { kind: "notFound" };
  const { status, body } = await callApi("GET", `/api/v1/meetups/${id}`);
  if (status === 404) return { kind: "notFound" };
  if (status !== 200) return { kind: "error" };
  return { kind: "found", meetup: toPublicMeetup(body as MeetupResponse) };
});

/** 목록을 읽는 횟수의 한도. 한 번에 50개다. */
const MAX_PAGES = 200;

/** 모집 중인 글의 번호. 하나라도 읽지 못하면 `null`이다. */
export async function listOpenMeetupIds(): Promise<number[] | null> {
  const ids = new Set<number>();
  let cursor: string | null = null;
  for (let page = 0; page < MAX_PAGES; page++) {
    const query = new URLSearchParams({ size: "50", ...(cursor !== null && { cursor }) });
    const { status, body } = await callApi("GET", `/api/v1/meetups?${query}`);
    if (status !== 200) return null;
    const { items, nextCursor } = body as {
      items: (MeetupResponse & { meetupId: number })[];
      nextCursor: string | null;
    };
    for (const item of items) if (isOpen(item)) ids.add(item.meetupId);
    if (nextCursor === null) break;
    cursor = nextCursor;
  }
  return [...ids];
}
