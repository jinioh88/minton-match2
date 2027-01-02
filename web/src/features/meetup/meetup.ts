import {
  type Area,
  areaLabel,
  levelLabel,
  type SkillLevel,
} from "@/features/profile/profile";
import { periodLabel } from "@/lib/korea-time";
import {
  type AppliedSnapshot,
  type Records,
  REMOVAL_REASONS,
  type RemovalReason,
  type Standing,
  standingOf,
} from "./participation";

/** 높은 급수부터. 화면에는 늘 이 순서로 놓는다. */
export const LEVELS: SkillLevel[] = ["S", "A", "B", "C", "D", "BEGINNER"];
/** 오늘부터 이만큼 뒤까지 올리고 찾는다. */
export const MAX_MEETUP_DAYS = 60;

export const TYPES = { PERSONAL: "개인", CLUB_GUEST: "모임 게스트" };
export const GENDER_CONDITIONS = { ANY: "무관", FEMALE_ONLY: "여성만", MALE_ONLY: "남성만" };
export const MATCH_TYPES = {
  MENS_DOUBLES: "남복",
  WOMENS_DOUBLES: "여복",
  MIXED_DOUBLES: "혼복",
  SINGLES: "단식",
};
export type MeetupType = keyof typeof TYPES;
export type GenderCondition = keyof typeof GENDER_CONDITIONS;
export type MatchType = keyof typeof MATCH_TYPES;

/** 낮을수록 높은 급수다. */
export const levelOrder = (level: SkillLevel) => LEVELS.indexOf(level);

export type LevelCount = { level: SkillLevel; count: number };
/** 급수 구간 하나. `label`은 `B~C`처럼 높은 급수를 앞에 쓴다. */
export type Slot = {
  /** 아직 올리지 않은 미리보기와 비회원의 화면에는 없다. */
  id?: number;
  label: string;
  capacity: number;
  seatsLeft: number;
  /** 내가 갈 수 있는 자리가 있는지. 노란색은 이 값으로만 칠한다. */
  forMe?: boolean;
  /** 자리와 성별 조건은 보지 않고 내 급수가 드는지만 본 값. */
  myLevelInRange?: boolean;
};

export type SlotResponse = {
  slotId?: number;
  minSkillLevel: SkillLevel;
  maxSkillLevel: SkillLevel;
  capacity: number;
  seatsLeft: number;
  forMe?: boolean | null;
  myLevelInRange?: boolean | null;
};

/** 명세의 `MeetupCard` 가운데 여기서 읽는 것. */
export type CardResponse = {
  meetupId?: number;
  type: MeetupType;
  status: string;
  startAt: string;
  endAt: string;
  area: Area;
  placeName: string;
  slots: SlotResponse[];
  composition: { skillLevel: SkillLevel; count: number }[];
  beginnerSeatsLeft?: number;
  forMe?: boolean | null;
  genderCondition?: GenderCondition;
  matchTypes?: MatchType[];
  feeWon?: number | null;
};

/** 명세의 `MeetupDetail` 가운데 여기서 읽는 것. */
export type MeetupResponse = CardResponse & Records & {
  description?: string | null;
  host?: { nickname: string };
  myEligibility?: { applicable: boolean; reason?: string | null };
  /** 주최자에게만 온다. */
  pendingApplicationCount?: number | null;
  /** 고칠 때마다 오른다. 수정할 때 그대로 보낸다. */
  version?: number;
  /** 이미 확보한 인원. 주최자에게만 온다. */
  reservedMembers?: { skillLevel: SkillLevel; count: number }[];
  scheduleConflict?: { kind: string; meetupId?: number | null } | null;
};

/** 목록의 카드. */
export type Card = {
  /** 아직 올리지 않은 미리보기에는 없다. */
  id?: number;
  period: string;
  location: string;
  slots: Slot[];
  composition: LevelCount[];
  tag: "forMe" | "beginner" | null;
  summary: string;
};

/** 누구에게나 보이는 모집 글. 급수와 구간은 높은 것부터 담는다. */
export type PublicMeetup = {
  status: "OPEN" | "CLOSED" | "CANCELED";
  period: string;
  location: string;
  /** 유형, 참가비, 성별, 경기 종류. */
  conditions: string;
  slots: Slot[];
  composition: LevelCount[];
  description: string;
};

/** 신청한 뒤 바뀐 것 하나. */
export type Change = { label: "일시" | "장소" | "참가비"; before: string; now: string };

/** 회원에게 보이는 모집 글. */
export type MemberMeetup = PublicMeetup & {
  hostNickname: string | null;
  gender: GenderCondition;
  /** 신청할 수 없는 이유. 신청할 수 있으면 `null`이다. */
  reason: string | null;
  startAt: string;
  areaCode: string;
  hosting: boolean;
  /** 내 신청이나 참가의 상태. 기록이 없으면 `null`이다. */
  standing: Standing | null;
  /** 이때부터 참가를 취소하면 늦은 취소다. */
  lateFrom: string | null;
  /** 신청한 뒤 일시나 장소가 바뀌어 언제 취소해도 늦은 취소가 아니다. */
  lateExempt: boolean;
  /** 주최자가 나를 내보낸 이유. 모르는 값이면 `null`이다. */
  removalReason: string | null;
  changes: Change[];
  conflict: { message: string; meetupId: number | null } | null;
};

/** 모집 중인지. 시작 시각이 지났으면 api가 아직 마감으로 바꾸지 않았어도 끝난 글이다. */
export const isOpen = ({ status, startAt }: Pick<CardResponse, "status" | "startAt">) =>
  status === "OPEN" && new Date(startAt).getTime() > Date.now();

const toComposition = (items: CardResponse["composition"]): LevelCount[] =>
  items
    .map(({ skillLevel, count }) => ({ level: skillLevel, count }))
    .sort((a, b) => levelOrder(a.level) - levelOrder(b.level));

const byLevel = (a: SlotResponse, b: SlotResponse) =>
  levelOrder(a.maxSkillLevel) - levelOrder(b.maxSkillLevel);

const locationOf = ({ area, placeName }: Pick<CardResponse, "area" | "placeName">) => `${areaLabel(area)} ${placeName}`;

/**
 * 화면에 쓰는 것만 골라 담는다.
 * 응답에 주최자나 다른 사람의 정보가 있어도 화면과 내려받는 내용에 들어가지 않는다.
 */
export function toPublicMeetup(body: MeetupResponse): PublicMeetup {
  const canceled = body.status === "CANCELED";
  return {
    // 나중에 생길 상태는 신청할 수 없는 글로 본다.
    status: canceled ? "CANCELED" : isOpen(body) ? "OPEN" : "CLOSED",
    period: periodLabel(body.startAt, body.endAt),
    location: locationOf(body),
    conditions: [
      TYPES[body.type],
      feeLabel(body.feeWon ?? null),
      `성별 ${GENDER_CONDITIONS[body.genderCondition ?? "ANY"]}`,
      ...(body.matchTypes ?? []).map((type) => MATCH_TYPES[type]),
    ].join(" · "),
    slots: [...body.slots].sort(byLevel).map(({ capacity, seatsLeft, ...slot }) => ({
      label: slotLabel(slot),
      capacity,
      seatsLeft,
    })),
    composition: canceled ? [] : toComposition(body.composition),
    description: canceled ? "" : (body.description?.trim() ?? ""),
  };
}

export const toSlot = (slot: SlotResponse): Slot => ({
  id: slot.slotId,
  label: slotLabel(slot),
  capacity: slot.capacity,
  seatsLeft: slot.seatsLeft,
  forMe: slot.forMe === true,
  myLevelInRange: slot.myLevelInRange === true,
});

const CHANGES: {
  label: Change["label"];
  fields: string[];
  textOf: (meetup: AppliedSnapshot) => string;
}[] = [
  {
    label: "일시",
    fields: ["START_AT", "END_AT"],
    textOf: ({ startAt, endAt }) => periodLabel(startAt, endAt),
  },
  { label: "장소", fields: ["AREA", "PLACE_NAME"], textOf: (meetup) => locationOf(meetup) },
  { label: "참가비", fields: ["FEE_WON"], textOf: ({ feeWon }) => feeLabel(feeWon ?? null) },
];

/** 신청할 때와 지금이 다른 것. 시작하기 전에 기다리거나 참가하는 사람에게만 보여준다. */
export function changesOf(
  records: Records,
  meetup: CardResponse,
  standing = standingOf(records, meetup),
): Change[] {
  const { appliedSnapshot: applied, changedSinceApplied = [] } = records.myApplication ?? {};
  if (!applied || (standing !== "pending" && standing !== "joined")) return [];
  return CHANGES.filter(({ fields }) =>
    fields.some((field) => changedSinceApplied.includes(field)),
  ).map(({ label, textOf }) => ({ label, before: textOf(applied), now: textOf(meetup) }));
}

/** 내 모임의 카드에 더하는 한 줄. `일시와 장소가 바뀌었어요` */
export function changeNote(changes: Change[]): string | null {
  const labels = changes.map(({ label }) => label);
  const last = labels.pop();
  return last ? `${labels.length > 0 ? `${labels.join(", ")}와 ` : ""}${last}가 바뀌었어요` : null;
}

export function toMemberMeetup(body: MeetupResponse): MemberMeetup {
  const standing = standingOf(body, body);
  return {
    ...toPublicMeetup(body),
    slots: [...body.slots].sort(byLevel).map(toSlot),
    hostNickname: body.host?.nickname ?? null,
    gender: body.genderCondition ?? "ANY",
    reason: body.myEligibility?.applicable ? null : (body.myEligibility?.reason ?? "UNKNOWN"),
    startAt: body.startAt,
    areaCode: body.area.code,
    // 마감되거나 취소된 글은 이유가 `HOST`가 아닐 수 있다.
    hosting: typeof body.pendingApplicationCount === "number" || body.myEligibility?.reason === "HOST",
    standing,
    lateFrom: body.myParticipation?.lateCancellationFrom ?? null,
    lateExempt: body.myParticipation?.lateCancellationExempt === true,
    removalReason: REMOVAL_REASONS[body.myParticipation?.removalReason as RemovalReason] ?? null,
    changes: changesOf(body, body, standing),
    conflict: toConflict(body.scheduleConflict),
  };
}

function toConflict(conflict: MeetupResponse["scheduleConflict"]): MemberMeetup["conflict"] {
  const meetupId = conflict?.meetupId ?? null;
  switch (conflict?.kind) {
    case "GOING":
      return { message: "같은 시간에 가기로 한 모임이 있어요", meetupId };
    case "APPLIED":
      return { message: "같은 시간에 신청한 모임이 있어요", meetupId };
    default:
      return null;
  }
}

export function toCard(body: CardResponse): Card {
  return {
    id: body.meetupId,
    period: periodLabel(body.startAt, body.endAt),
    location: locationOf(body),
    slots: [...body.slots].sort(byLevel).map(toSlot),
    composition: toComposition(body.composition),
    tag: body.forMe ? "forMe" : (body.beginnerSeatsLeft ?? 0) > 0 ? "beginner" : null,
    summary: `${TYPES[body.type]} · ${feeLabel(body.feeWon ?? null)}`,
  };
}

const slotLabel = ({
  maxSkillLevel: high,
  minSkillLevel: low,
}: Pick<SlotResponse, "maxSkillLevel" | "minSkillLevel">) =>
  high === low ? levelLabel(high) : `${levelLabel(high)}~${levelLabel(low)}`;

export const seatsLabel = ({ seatsLeft }: Slot) => (seatsLeft > 0 ? `${seatsLeft}자리` : "마감");

/** `0`은 무료, `null`은 주최자가 적지 않은 것이다. */
const feeLabel = (won: number | null) =>
  won === null ? "참가비 미입력" : won === 0 ? "무료" : `${won.toLocaleString("ko-KR")}원`;

/** 회원이 지금 신청할 수 있는지. */
export const canApply = (meetup: MemberMeetup) =>
  meetup.status === "OPEN" && !meetup.hosting && meetup.reason === null;

/** 신청할 수 없는 회원에게 버튼 대신 보여줄 이유. 신청할 수 있으면 `null`이다. */
export function blockedReason(meetup: MemberMeetup, myLevel: SkillLevel): string | null {
  // 마감된 글은 누가 보든 같은 이유를 보여준다.
  if (meetup.status !== "OPEN") return "모집이 끝났어요";
  switch (meetup.reason) {
    case null:
      return null;
    case "NO_SLOT_FOR_MY_LEVEL":
      return `${levelLabel(myLevel)} 급수는 모집하지 않아요`;
    case "GENDER_NOT_MATCHED":
      return `${GENDER_CONDITIONS[meetup.gender]} 신청할 수 있어요`;
    case "SLOT_FULL": {
      const mine = meetup.slots.find(({ myLevelInRange }) => myLevelInRange);
      return mine ? `${mine.label} 자리가 모두 찼어요` : "자리가 모두 찼어요";
    }
    case "NOT_OPEN":
      return "모집이 끝났어요";
    default:
      return "지금은 신청할 수 없어요";
  }
}

/** 내 급수가 드는데 갈 수 없는 구간의 이유. 내가 연 모임에는 적지 않는다. */
export function slotNote(meetup: MemberMeetup, slot: Slot): string | null {
  if (!slot.myLevelInRange || slot.forMe) return null;
  if (meetup.status !== "OPEN" || meetup.hosting) return null;
  if (slot.seatsLeft === 0) return "자리가 찼어요";
  return meetup.reason === "GENDER_NOT_MATCHED" ? "성별 조건이 맞지 않아요" : null;
}

/** 메신저 미리보기의 글. 바뀌는 남은 자리는 넣지 않는다. */
export function previewOf(meetup: PublicMeetup): { title: string; description: string } {
  const canceled = meetup.status === "CANCELED";
  return {
    title: `${canceled ? "[취소] " : ""}${meetup.period} ${meetup.location}`,
    description: canceled
      ? "취소된 모임이에요"
      : `${meetup.slots.map(({ label }) => label).join(", ")} 모집 · ${meetup.conditions}`,
  };
}
