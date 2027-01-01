import { createPagedList } from "@/lib/paged-list";
import type { CardResponse } from "./meetup";
import type { MyMeetup } from "./participation";

const found = createPagedList<CardResponse & { meetupId: number }>(({ meetupId }) => meetupId);
const mine = createPagedList<MyMeetup>(({ meetup }) => meetup.meetupId);

/** 찾기의 목록. */
export const useMeetupList = found.usePagedList;
/** 내 모임의 목록. */
export const useMyMeetupList = mine.usePagedList;

/** 모임을 올리거나 신청하는 등 목록의 내용이 바뀌었을 때 버린다. */
export function dropMeetupLists(): void {
  found.drop();
  mine.drop();
}
