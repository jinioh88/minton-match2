import { createPagedList } from "@/lib/paged-list";
import type { CardResponse } from "./meetup";

type Item = CardResponse & { meetupId: number };

const list = createPagedList<Item>(({ meetupId }) => meetupId);

/** 찾기의 목록. */
export const useMeetupList = list.usePagedList;
/** 모임을 올리거나 신청하는 등 목록의 내용이 바뀌었을 때 버린다. */
export const dropMeetupList = list.drop;
