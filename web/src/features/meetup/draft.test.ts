import { expect, test } from "vitest";
import {
  addSlot,
  emptyDraft,
  endOptions,
  feeError,
  isEmpty,
  type MeetupDraft,
  minuteLabel,
  pickDay,
  pickStart,
  placeError,
  previewCard,
  scheduleError,
  slotError,
  startOptions,
  toRequest,
} from "./draft";
import { toCard } from "./meetup";

const AREA = { code: "11380", name: "은평구", sido: "서울특별시" };
// 한국 시간 2027-01-05 14:10
const NOW = Date.parse("2027-01-05T05:10:00Z");

const DRAFT: MeetupDraft = {
  ...emptyDraft(),
  day: "2027-01-05",
  ...pickStart(23 * 60),
  place: "  은평체육관 ",
  slots: [
    { key: 0, high: "D", low: "BEGINNER", capacity: 2 },
    { key: 1, high: "B", low: "C", capacity: 4 },
  ],
  reserved: { C: 3, A: 0 },
};

test("오늘이면 지난 시각을 빼고, 종료는 30분 뒤부터 12시간 뒤까지다", () => {
  expect(startOptions("2027-01-05", NOW)[0]).toBe(14 * 60 + 30);
  expect(startOptions("2027-01-06", NOW)).toHaveLength(48);
  const ends = endOptions(23 * 60);
  expect([ends[0], ends.at(-1)].map((minute) => minuteLabel(minute!))).toEqual([
    "23:30",
    "다음 날 11:00",
  ]);
  expect(minuteLabel(pickStart(22 * 60).end)).toBe("다음 날 01:00");
});

test("오늘로 바꿔 시작 시각이 지난 것이 되면 비운다", () => {
  const draft = { ...DRAFT, day: "2027-01-06", ...pickStart(9 * 60) };
  expect(pickDay(draft, "2027-01-05", NOW)).toEqual({ day: "2027-01-05", start: null, end: null });
  expect(pickDay(draft, "2027-01-07", NOW)).toEqual({ day: "2027-01-07" });
});

test("첫 단계에서 빠진 것을 차례대로 알린다", () => {
  const empty = emptyDraft();
  expect(scheduleError(empty, AREA, NOW)).toBe("날짜를 골라 주세요");
  expect(scheduleError({ ...empty, day: "2027-01-05" }, AREA, NOW)).toBe("시작 시각을 골라 주세요");
  expect(scheduleError({ ...DRAFT, ...pickStart(14 * 60) }, AREA, NOW)).toContain("지났어요");
  expect(scheduleError(DRAFT, null, NOW)).toBe("지역을 골라 주세요");
  expect(scheduleError(DRAFT, AREA, NOW)).toBeNull();
  expect(placeError({ ...empty, place: " 가 " })).not.toBeNull();
  expect(placeError(DRAFT)).toBeNull();
});

test("구간이 겹치거나 순서가 뒤집히면 바로 알리고, 덜 고른 것은 넘어갈 때만 알린다", () => {
  const slot = (high: "B" | "C" | "D" | null, low: "C" | "D" | null, key = 0) => ({
    key,
    high,
    low,
    capacity: 1,
  });
  expect(slotError([slot("D", "C")])).toContain("더 높은 급수");
  expect(slotError([slot("B", "C"), slot("C", "D", 1)])).toContain("C 급수가 두 구간에");
  expect(slotError([slot("B", null)])).toBeNull();
  expect(slotError([slot("B", null)], true)).toBe("모집할 급수를 골라 주세요");
  expect(slotError(DRAFT.slots, true)).toBeNull();
  expect(new Set(addSlot([slot("B", "C", 4), slot("D", "D", 2)]).map(({ key }) => key)).size).toBe(3);
});

test("무료와 적지 않은 참가비를 구분해 보낸다", () => {
  expect(toRequest(DRAFT, AREA).feeWon).toBeNull();
  expect(toRequest({ ...DRAFT, free: true }, AREA).feeWon).toBe(0);
  expect(toRequest({ ...DRAFT, fee: "8000" }, AREA).feeWon).toBe(8000);
  expect(feeError({ ...DRAFT, fee: "100001" })).not.toBeNull();
  expect(feeError({ ...DRAFT, fee: "100000" })).toBeNull();
});

test("선택 항목을 비워도 보낼 수 있다", () => {
  expect(toRequest(DRAFT, AREA)).toEqual({
    type: "PERSONAL",
    startAt: "2027-01-05T14:00:00Z",
    endAt: "2027-01-05T17:00:00Z",
    areaCode: "11380",
    placeName: "은평체육관",
    slots: [
      { minSkillLevel: "BEGINNER", maxSkillLevel: "D", capacity: 2 },
      { minSkillLevel: "C", maxSkillLevel: "B", capacity: 4 },
    ],
    reservedMembers: [{ skillLevel: "C", count: 3 }],
    genderCondition: "ANY",
    matchTypes: [],
    feeWon: null,
  });
});

test("미리보기는 올린 뒤의 카드와 같다", () => {
  const { slots, ...body } = toRequest(DRAFT, AREA);
  const response = {
    ...body,
    status: "OPEN",
    area: AREA,
    slots: slots.map((slot) => ({ ...slot, seatsLeft: slot.capacity, forMe: false })).reverse(),
    composition: [{ skillLevel: "C" as const, count: 4 }],
    beginnerSeatsLeft: 2,
    forMe: false,
  };
  const preview = previewCard(DRAFT, AREA, [{ skillLevel: "C", count: 1 }]);
  expect(preview).toEqual(toCard(response));
  expect(preview.tag).toBe("beginner");
  expect(preview.period).toBe("화 01/05 23:00~다음 날 02:00");
});

test("적은 것이 있을 때만 나가기 전에 확인한다", () => {
  expect(isEmpty({ ...emptyDraft(), step: 1, reserved: { C: 0 } })).toBe(true);
  expect(isEmpty({ ...emptyDraft(), place: "가" })).toBe(false);
  expect(isEmpty({ ...emptyDraft(), reserved: { C: 1 } })).toBe(false);
});
