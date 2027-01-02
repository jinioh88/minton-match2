import { type Area, levelLabel, type SkillLevel } from "@/features/profile/profile";
import { clockLabel, instantOf, koreaDay, koreaMinutes } from "@/lib/korea-time";
import {
  type Card,
  type CardResponse,
  type GenderCondition,
  LEVELS,
  levelOrder,
  type MatchType,
  type MeetupType,
  toCard,
} from "./meetup";

export const MAX_SLOTS = 6;
export const MAX_CAPACITY = 20;
export const MAX_RESERVED = 30;
export const MAX_PLACE = 30;
export const MAX_DESCRIPTION = 500;
const MIN_PLACE = 2;
const MAX_FEE = 100_000;

const TIME_STEP = 30;
const DAY = 24 * 60;
const MAX_LENGTH = 12 * 60;
const DEFAULT_LENGTH = 3 * 60;

export type SlotDraft = {
  key: number;
  high: SkillLevel | null;
  low: SkillLevel | null;
  capacity: number;
  /** 이미 올린 구간의 번호와 승인한 사람 수. 새로 더한 구간에는 없다. */
  slotId?: number;
  taken?: number;
};

/** 적고 있는 모임. 이 탭에 저장했다가 이어서 적는다. */
export type MeetupDraft = {
  step: number;
  type: MeetupType;
  day: string | null;
  /** 고른 날의 0시부터 센 분. `end`는 자정을 넘기면 하루보다 크다. */
  start: number | null;
  end: number | null;
  /** 고르지 않으면 선호 동네의 첫 번째를 쓴다. */
  area: Area | null;
  place: string;
  slots: SlotDraft[];
  reserved: Partial<Record<SkillLevel, number>>;
  gender: GenderCondition;
  matchTypes: MatchType[];
  free: boolean;
  fee: string;
  description: string;
  /** 연결이 끊겨 올라갔는지 모르는 내용. */
  unconfirmed: string | null;
};

const newSlot = (key: number): SlotDraft => ({ key, high: null, low: null, capacity: 1 });

export const emptyDraft = (): MeetupDraft => ({
  step: 0,
  type: "PERSONAL",
  day: null,
  start: null,
  end: null,
  area: null,
  place: "",
  slots: [newSlot(0)],
  reserved: {},
  gender: "ANY",
  matchTypes: [],
  free: false,
  fee: "",
  description: "",
  unconfirmed: null,
});

/** 적은 것이 없는지. 나갈 때 확인할지 정한다. */
export function isEmpty(draft: MeetupDraft): boolean {
  const reserved = Object.values(draft.reserved).some((count) => count > 0);
  const content = { ...draft, step: 0, reserved: {}, unconfirmed: null };
  return !reserved && JSON.stringify(content) === JSON.stringify(emptyDraft());
}

export const addSlot = (slots: SlotDraft[]): SlotDraft[] => [
  ...slots,
  newSlot(Math.max(...slots.map(({ key }) => key)) + 1),
];

/** 고를 수 있는 시작 시각. 오늘이면 지난 시각을 뺀다. */
export function startOptions(day: string | null, now = Date.now()): number[] {
  const passed = day === koreaDay(now) ? koreaMinutes(now) : -1;
  return range(0, DAY - TIME_STEP).filter((minute) => minute > passed);
}

export const endOptions = (start: number) => range(start + TIME_STEP, start + MAX_LENGTH);

const range = (from: number, to: number) =>
  Array.from({ length: (to - from) / TIME_STEP + 1 }, (_, index) => from + index * TIME_STEP);

/** `14:00`, 자정을 넘기면 `다음 날 01:00`. */
export const minuteLabel = (minute: number) =>
  minute >= DAY ? `다음 날 ${clockLabel(minute - DAY)}` : clockLabel(minute);

/** 날을 바꿔 시작 시각이 지난 것이 되면 비운다. */
export function pickDay(draft: MeetupDraft, day: string, now = Date.now()): Partial<MeetupDraft> {
  return draft.start !== null && !startOptions(day, now).includes(draft.start)
    ? { day, start: null, end: null }
    : { day };
}

export const pickStart = (start: number) => ({ start, end: start + DEFAULT_LENGTH });

/** 급수를 잘못 골랐으면 이유. 아직 고르는 중인 것은 `strict`일 때만 알린다. */
export function slotError(slots: SlotDraft[], strict = false): string | null {
  const seen = new Set<SkillLevel>();
  for (const { high, low } of slots) {
    if (high && low && levelOrder(high) > levelOrder(low)) {
      return "높은 급수에 더 높은 급수를 골라 주세요";
    }
  }
  for (const { high, low } of slots) {
    if (!high || !low) continue;
    for (const level of LEVELS.slice(levelOrder(high), levelOrder(low) + 1)) {
      if (seen.has(level)) {
        return `${levelLabel(level)} 급수가 두 구간에 들어 있어요. 겹치지 않게 골라 주세요`;
      }
      seen.add(level);
    }
  }
  if (strict && slots.some(({ high, low }) => !high || !low)) return "모집할 급수를 골라 주세요";
  return null;
}

/** 첫 단계에서 빠지거나 틀린 것. 장소는 입력창 아래에 따로 알린다. */
export function scheduleError(
  { day, start }: MeetupDraft,
  area: Area | null,
  now = Date.now(),
): string | null {
  if (day === null) return "날짜를 골라 주세요";
  if (start === null) return "시작 시각을 골라 주세요";
  if (Date.parse(instantOf(day, start)) <= now) return "시작 시각이 지났어요. 다시 골라 주세요";
  if (!area) return "지역을 골라 주세요";
  return null;
}

export function placeError({ place }: MeetupDraft): string | null {
  const { length } = place.trim();
  return length < MIN_PLACE || length > MAX_PLACE
    ? `체육관 이름을 ${MIN_PLACE}~${MAX_PLACE}자로 적어 주세요`
    : null;
}

/** `0`은 무료, `null`은 적지 않은 것이다. */
const feeWon = ({ free, fee }: MeetupDraft) => (free ? 0 : fee === "" ? null : Number(fee));

export const feeError = (draft: MeetupDraft) =>
  (feeWon(draft) ?? 0) > MAX_FEE ? "참가비는 10만 원까지 적을 수 있어요" : null;

export const reservedOf = ({ reserved }: MeetupDraft) =>
  LEVELS.flatMap((skillLevel) => {
    const count = reserved[skillLevel] ?? 0;
    return count > 0 ? [{ skillLevel, count }] : [];
  });

/** API에 보낼 내용. 앞의 단계를 모두 마친 뒤에 부른다. */
export function toRequest(draft: MeetupDraft, area: Area) {
  const reservedMembers = reservedOf(draft);
  const description = draft.description.trim();
  return {
    type: draft.type,
    startAt: instantOf(draft.day!, draft.start!),
    endAt: instantOf(draft.day!, draft.end!),
    areaCode: area.code,
    placeName: draft.place.trim(),
    slots: draft.slots.map(({ high, low, capacity }) => ({
      minSkillLevel: low!,
      maxSkillLevel: high!,
      capacity,
    })),
    ...(reservedMembers.length > 0 && { reservedMembers }),
    genderCondition: draft.gender,
    matchTypes: draft.matchTypes,
    feeWon: feeWon(draft),
    ...(description && { description }),
  };
}

/** 올린 뒤에 보일 카드. `joined`는 확보한 인원 말고 모인 사람이고 주최자도 들어간다. */
export function previewCard(
  draft: MeetupDraft,
  area: Area,
  joined: { skillLevel: SkillLevel; count: number }[],
): Card {
  const { slots: requested, ...request } = toRequest(draft, area);
  const slots = requested.map((slot, index) => ({
    ...slot,
    seatsLeft: slot.capacity - (draft.slots[index].taken ?? 0),
  }));
  const counts = new Map<SkillLevel, number>();
  for (const { skillLevel, count } of [...reservedOf(draft), ...joined]) {
    counts.set(skillLevel, (counts.get(skillLevel) ?? 0) + count);
  }
  const response: CardResponse = {
    ...request,
    status: "OPEN",
    area,
    slots,
    composition: [...counts].map(([skillLevel, count]) => ({ skillLevel, count })),
    beginnerSeatsLeft: slots
      .filter(({ minSkillLevel }) => minSkillLevel === "BEGINNER")
      .reduce((total, { seatsLeft }) => total + seatsLeft, 0),
  };
  return toCard(response);
}
