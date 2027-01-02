import type { Area, SkillLevel } from "@/features/profile/profile";
import { koreaDay, koreaMinutes } from "@/lib/korea-time";
import { emptyDraft, type MeetupDraft, reservedOf, type SlotDraft, toRequest } from "./draft";
import { levelOrder, type MeetupResponse } from "./meetup";
import { hasStarted, peopleLabel } from "./participation";

const MINUTE = 60 * 1000;

/** 지금 글의 내용으로 채운다. 주최자가 읽은 상세여야 한다. */
export function draftOf(meetup: MeetupResponse): MeetupDraft {
  const start = koreaMinutes(meetup.startAt);
  const { feeWon } = meetup;
  return {
    ...emptyDraft(),
    type: meetup.type,
    day: koreaDay(meetup.startAt),
    start,
    end: start + (Date.parse(meetup.endAt) - Date.parse(meetup.startAt)) / MINUTE,
    area: meetup.area,
    place: meetup.placeName,
    slots: [...meetup.slots]
      .sort((a, b) => levelOrder(a.maxSkillLevel) - levelOrder(b.maxSkillLevel))
      .map(({ slotId, maxSkillLevel, minSkillLevel, capacity, seatsLeft }, key) => ({
        key,
        high: maxSkillLevel,
        low: minSkillLevel,
        capacity,
        slotId,
        taken: capacity - seatsLeft,
      })),
    reserved: Object.fromEntries(
      (meetup.reservedMembers ?? []).map(({ skillLevel, count }) => [skillLevel, count]),
    ),
    gender: meetup.genderCondition ?? "ANY",
    matchTypes: meetup.matchTypes ?? [],
    free: feeWon === 0,
    fee: feeWon ? String(feeWon) : "",
    description: meetup.description ?? "",
  };
}

/** 확보한 인원 말고 모인 사람. 주최자와 승인한 참가자다. */
export function joinedOf({ composition, reservedMembers = [] }: MeetupResponse) {
  const reserved = (level: SkillLevel) =>
    reservedMembers.find(({ skillLevel }) => skillLevel === level)?.count ?? 0;
  return composition
    .map(({ skillLevel, count }) => ({ skillLevel, count: count - reserved(skillLevel) }))
    .filter(({ count }) => count > 0);
}

/** 남겨 둔 내용을 이어서 고친다. 그사이 승인한 사람 수는 지금 것을 쓴다. */
export const resume = (saved: MeetupDraft, original: MeetupDraft): MeetupDraft => ({
  ...saved,
  slots: saved.slots.map((slot) => ({
    ...slot,
    taken: original.slots.find(({ slotId }) => slotId === slot.slotId)?.taken,
  })),
});

const rangesOf = (slots: SlotDraft[]) =>
  slots.map(({ high, low, capacity }) => `${high}~${low} ${capacity}`).sort();

/** 바꾼 것이 없는지. 덜 고른 것이 있어도 견줄 수 있다. */
export function isSame(a: MeetupDraft, b: MeetupDraft): boolean {
  const [one, other] = [a, b].map((draft) =>
    JSON.stringify({
      ...draft,
      step: 0,
      unconfirmed: null,
      slots: rangesOf(draft.slots),
      reserved: reservedOf(draft),
      matchTypes: [...draft.matchTypes].sort(),
    }),
  );
  return one === other;
}

/** 명세의 `MeetupUpdateRequest`에서 `version`을 뺀 것. 지운 항목도 적는다. */
function contentOf(draft: MeetupDraft, area: Area, original: MeetupDraft) {
  const request = toRequest(draft, area);
  const kept = new Set(draft.slots.map(({ slotId }) => slotId));
  return {
    ...request,
    slots: request.slots.map((slot, index) => {
      const { slotId, high, low } = draft.slots[index];
      // 지웠다가 같은 급수로 다시 더한 것은 원래 구간으로 본다. 기다리는 신청이 달려 있을 수 있다.
      const before = original.slots.find(
        (item) => !kept.has(item.slotId) && item.high === high && item.low === low,
      );
      const id = slotId ?? before?.slotId;
      return id === undefined ? slot : { slotId: id, ...slot };
    }),
    reservedMembers: request.reservedMembers ?? [],
    description: request.description ?? null,
  };
}

type Content = ReturnType<typeof contentOf>;

/** 바꾼 항목만 담는다. 바꾼 것이 없으면 `null`이다. */
export function changedOf(
  draft: MeetupDraft,
  area: Area,
  original: MeetupDraft,
): Partial<Content> | null {
  const before = contentOf(original, original.area!, original);
  const now = contentOf(draft, area, original);
  const isChanged = (key: keyof Content) => {
    if (key === "slots") {
      return String(rangesOf(draft.slots)) !== String(rangesOf(original.slots));
    }
    if (key === "matchTypes") {
      return String([...now.matchTypes].sort()) !== String([...before.matchTypes].sort());
    }
    return JSON.stringify(now[key]) !== JSON.stringify(before[key]);
  };
  const keys = (Object.keys(now) as (keyof Content)[]).filter(isChanged);
  return keys.length > 0 ? Object.fromEntries(keys.map((key) => [key, now[key]])) : null;
}

/**
 * 저장할 때 보낼 것. 보낼 것이 없으면 `null`이다.
 *
 * 답을 놓친 수정은 이미 저장됐을 수 있다. 그 뒤 일부를 되돌렸을 때 나머지만 보내면 서버의 값과 같아
 * 성공으로 답하고, 되돌린 것은 저장되지 않는다. 그래서 답을 놓친 뒤에는 늘 모두 보낸다.
 */
export const updateOf = (draft: MeetupDraft, area: Area, original: MeetupDraft) =>
  draft.unconfirmed === null ? changedOf(draft, area, original) : contentOf(draft, area, original);

/** 일시나 장소를 바꿔 알릴 사람이 있으면 확인하는 창의 글. 보낼 것이 아니라 바꾼 것으로 정한다. */
export function confirmationOf(
  changed: Partial<Content> | null,
  applicants: number,
  participants: number,
): { title: string; message: string } | null {
  const what = [
    ...(changed?.startAt !== undefined || changed?.endAt !== undefined ? ["일시"] : []),
    ...(changed?.areaCode !== undefined || changed?.placeName !== undefined ? ["장소"] : []),
  ].join("와 ");
  const people = peopleLabel(applicants, participants);
  if (!what || !people) return null;
  return {
    title: `${what}를 바꿀까요?`,
    message: `${people}에게 알려요. 바뀌기 전에 신청한 사람은 참가를 취소해도 늦은 취소로 기록되지 않아요`,
  };
}

/** 고칠 수 없는 글이면 그 이유. */
export function editBlockedReason(
  { status, startAt }: MeetupResponse,
  hosting: boolean,
): string | null {
  if (!hosting) return "내가 연 모임만 수정할 수 있어요";
  if (status === "CANCELED") return "취소한 모임은 수정할 수 없어요";
  return hasStarted(startAt) ? "시작한 모임은 수정할 수 없어요" : null;
}
