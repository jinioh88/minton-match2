import { expect, test } from "vitest";
import { previewCard, toRequest } from "./draft";
import {
  changedOf,
  confirmationOf,
  draftOf,
  editBlockedReason,
  isSame,
  joinedOf,
  resume,
  updateOf,
} from "./edit";
import { type MeetupResponse, toCard } from "./meetup";

const AREA = { code: "11380", name: "은평구", sido: "서울특별시" };
const MEETUP: MeetupResponse = {
  meetupId: 1,
  type: "CLUB_GUEST",
  status: "OPEN",
  // 한국 시간 1월 5일 23:00부터 다음 날 02:00까지
  startAt: "2027-01-05T14:00:00Z",
  endAt: "2027-01-05T17:00:00Z",
  area: AREA,
  placeName: "은평체육관",
  slots: [
    { slotId: 11, minSkillLevel: "BEGINNER", maxSkillLevel: "D", capacity: 2, seatsLeft: 2 },
    { slotId: 12, minSkillLevel: "C", maxSkillLevel: "B", capacity: 4, seatsLeft: 1 },
  ],
  // 주최자 B, 확보한 인원 C 2명, 승인한 C 2명과 B 1명
  composition: [
    { skillLevel: "B", count: 2 },
    { skillLevel: "C", count: 4 },
  ],
  reservedMembers: [{ skillLevel: "C", count: 2 }],
  beginnerSeatsLeft: 2,
  genderCondition: "ANY",
  matchTypes: ["MIXED_DOUBLES", "MENS_DOUBLES"],
  feeWon: 12000,
  description: "셔틀콕은 준비해 둘게요.",
  version: 3,
};
const original = draftOf(MEETUP);
const update = (changes: Partial<typeof original>) =>
  updateOf({ ...original, ...changes }, AREA, original);

test("지금 글의 내용을 그대로 채우고, 바꾸지 않으면 보낼 것이 없다", () => {
  expect(toRequest(original, AREA)).toMatchObject({
    type: "CLUB_GUEST",
    startAt: MEETUP.startAt,
    endAt: MEETUP.endAt,
    reservedMembers: MEETUP.reservedMembers,
    feeWon: 12000,
    description: MEETUP.description,
  });
  expect(original.slots.map(({ slotId, taken }) => [slotId, taken])).toEqual([
    [12, 3],
    [11, 0],
  ]);
  expect(isSame(original, { ...original, step: 2, reserved: { C: 2, A: 0 } })).toBe(true);
  expect(update({})).toBeNull();
  expect(update({ matchTypes: ["MENS_DOUBLES", "MIXED_DOUBLES"] })).toBeNull();
});

test.each([
  [null, "", false],
  [0, "", true],
  [8000, "8000", false],
])("참가비 %s를 그대로 채운다", (feeWon, fee, free) => {
  const draft = draftOf({ ...MEETUP, feeWon });
  expect([draft.fee, draft.free]).toEqual([fee, free]);
  expect(toRequest(draft, AREA).feeWon).toBe(feeWon);
});

test("바꾼 항목만 보내고, 비운 것은 지운다고 적는다", () => {
  expect(update({ place: "새빛체육관 " })).toEqual({ placeName: "새빛체육관" });
  expect(update({ fee: "" })).toEqual({ feeWon: null });
  expect(update({ description: " " })).toEqual({ description: null });
  expect(update({ reserved: { C: 0 } })).toEqual({ reservedMembers: [] });
  expect(update({ end: original.end! + 30 })).toEqual({ endAt: "2027-01-05T17:30:00Z" });
});

test("구간은 번호와 함께 모두 보내고, 지웠다가 다시 더한 것은 원래 번호를 쓴다", () => {
  const [high, low] = original.slots;
  const again = { key: 5, high: low.high, low: low.low, capacity: low.capacity };
  expect(update({ slots: [high, again] })).toBeNull();
  expect(update({ slots: [{ ...high, capacity: 5 }, again, { key: 6, high: "A", low: "A", capacity: 1 }] }))
    .toEqual({
      slots: [
        { slotId: 12, minSkillLevel: "C", maxSkillLevel: "B", capacity: 5 },
        { slotId: 11, minSkillLevel: "BEGINNER", maxSkillLevel: "D", capacity: 2 },
        { minSkillLevel: "A", maxSkillLevel: "A", capacity: 1 },
      ],
    });
});

test("답을 놓친 뒤에는 모두든 일부든 되돌려도 늘 모두 보낸다", () => {
  const all = { startAt: MEETUP.startAt, placeName: "은평체육관", feeWon: 12000 };
  expect(update({ unconfirmed: "{}" })).toMatchObject(all);
  // 장소와 한마디를 바꿨다가 장소만 되돌렸다. 한마디만 보내면 서버가 성공으로 답한다.
  const half = { ...original, unconfirmed: "{}", description: "바꾼 한마디" };
  expect(updateOf(half, AREA, original)).toMatchObject({ ...all, description: "바꾼 한마디" });
  // 모두 보내도 바꾸지 않은 일시와 장소를 바꾼다고 묻지 않는다.
  expect(changedOf(half, AREA, original)).toEqual({ description: "바꾼 한마디" });
  expect(confirmationOf(changedOf(half, AREA, original), 1, 1)).toBeNull();
  expect(confirmationOf(changedOf({ ...original, unconfirmed: "{}" }, AREA, original), 1, 1)).toBeNull();
});

test("미리보기에는 승인한 사람과 주최자가 그대로 있다", () => {
  const preview = previewCard(original, AREA, joinedOf(MEETUP));
  expect(preview).toEqual({
    ...toCard(MEETUP),
    id: undefined,
    slots: toCard(MEETUP).slots.map((slot) => ({ ...slot, id: undefined })),
  });
  expect(joinedOf(MEETUP)).toEqual([
    { skillLevel: "B", count: 2 },
    { skillLevel: "C", count: 2 },
  ]);
});

test("이어서 고칠 때 승인한 사람 수는 지금 것을 쓴다", () => {
  const saved = { ...original, slots: original.slots.map((slot) => ({ ...slot, taken: 0 })) };
  expect(resume(saved, original).slots.map(({ taken }) => taken)).toEqual([3, 0]);
});

test("일시나 장소를 바꾸고 알릴 사람이 있을 때만 확인한다", () => {
  const place = update({ place: "새빛체육관" })!;
  expect(confirmationOf(place, 0, 0)).toBeNull();
  expect(confirmationOf(update({ fee: "1000" })!, 2, 3)).toBeNull();
  expect(confirmationOf(place, 2, 3)).toMatchObject({
    title: "장소를 바꿀까요?",
    message: expect.stringContaining("기다리는 신청자 2명과 참가자 3명에게 알려요."),
  });
  expect(confirmationOf({ ...place, ...update({ end: original.end! + 30 }) }, 0, 1)).toMatchObject({
    title: "일시와 장소를 바꿀까요?",
    message: expect.stringMatching(/^참가자 1명에게/),
  });
});

test("고칠 수 없는 글이면 이유를 알린다", () => {
  const startAt = new Date(Date.now() + 3_600_000).toISOString();
  expect(editBlockedReason({ ...MEETUP, startAt }, true)).toBeNull();
  expect(editBlockedReason({ ...MEETUP, startAt, status: "CLOSED" }, true)).toBeNull();
  expect(editBlockedReason({ ...MEETUP, startAt }, false)).toContain("내가 연 모임만");
  expect(editBlockedReason({ ...MEETUP, startAt, status: "CANCELED" }, true)).toContain("취소한");
  expect(editBlockedReason({ ...MEETUP, startAt: "2020-01-01T00:00:00Z" }, true)).toContain("시작한");
});
