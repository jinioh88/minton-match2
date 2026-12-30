import { type Area, areaLabel, levelLabel, type SkillLevel } from "@/features/profile/profile";

const LEVELS: SkillLevel[] = ["BEGINNER", "D", "C", "B", "A", "S"];
const TYPES = { PERSONAL: "개인", CLUB_GUEST: "모임 게스트" };
const GENDERS = { ANY: "무관", FEMALE_ONLY: "여성만", MALE_ONLY: "남성만" };
const MATCH_TYPES = {
  MENS_DOUBLES: "남복",
  WOMENS_DOUBLES: "여복",
  MIXED_DOUBLES: "혼복",
  SINGLES: "단식",
};

export type LevelCount = { level: SkillLevel; count: number };
/** 급수 구간 하나. `label`은 `B~C`처럼 높은 급수를 앞에 쓴다. */
export type Slot = { label: string; capacity: number; seatsLeft: number };

/** 명세의 `MeetupDetail` 가운데 여기서 읽는 것. */
export type MeetupResponse = {
  type: keyof typeof TYPES;
  status: string;
  startAt: string;
  endAt: string;
  area: Area;
  placeName: string;
  slots: {
    minSkillLevel: SkillLevel;
    maxSkillLevel: SkillLevel;
    capacity: number;
    seatsLeft: number;
  }[];
  composition: { skillLevel: SkillLevel; count: number }[];
  genderCondition?: keyof typeof GENDERS;
  matchTypes?: (keyof typeof MATCH_TYPES)[];
  feeWon?: number | null;
  description?: string | null;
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

/** 모집 중인지. 시작 시각이 지났으면 api가 아직 마감으로 바꾸지 않았어도 끝난 글이다. */
export const isOpen = ({ status, startAt }: Pick<MeetupResponse, "status" | "startAt">) =>
  status === "OPEN" && new Date(startAt).getTime() > Date.now();

/**
 * 화면에 쓰는 것만 골라 담는다.
 * 응답에 주최자나 다른 사람의 정보가 있어도 화면과 내려받는 내용에 들어가지 않는다.
 */
export function toPublicMeetup(body: MeetupResponse): PublicMeetup {
  const order = (level: SkillLevel) => LEVELS.indexOf(level);
  const canceled = body.status === "CANCELED";
  return {
    // 나중에 생길 상태는 신청할 수 없는 글로 본다.
    status: canceled ? "CANCELED" : isOpen(body) ? "OPEN" : "CLOSED",
    period: periodLabel(body.startAt, body.endAt),
    location: `${areaLabel(body.area)} ${body.placeName}`,
    conditions: [
      TYPES[body.type],
      feeLabel(body.feeWon ?? null),
      `성별 ${GENDERS[body.genderCondition ?? "ANY"]}`,
      ...(body.matchTypes ?? []).map((type) => MATCH_TYPES[type]),
    ].join(" · "),
    slots: [...body.slots]
      .sort((a, b) => order(b.maxSkillLevel) - order(a.maxSkillLevel))
      .map(({ minSkillLevel, maxSkillLevel, capacity, seatsLeft }) => ({
        label: rangeLabel(maxSkillLevel, minSkillLevel),
        capacity,
        seatsLeft,
      })),
    composition: canceled
      ? []
      : body.composition
          .map(({ skillLevel, count }) => ({ level: skillLevel, count }))
          .sort((a, b) => order(b.level) - order(a.level)),
    description: canceled ? "" : (body.description?.trim() ?? ""),
  };
}

const rangeLabel = (high: SkillLevel, low: SkillLevel) =>
  high === low ? levelLabel(high) : `${levelLabel(high)}~${levelLabel(low)}`;

/** `0`은 무료, `null`은 주최자가 적지 않은 것이다. */
const feeLabel = (won: number | null) =>
  won === null ? "참가비 미입력" : won === 0 ? "무료" : `${won.toLocaleString("ko-KR")}원`;

const KOREA = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  month: "2-digit",
  day: "2-digit",
  weekday: "short",
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
});

/** 한국 시간으로 `수 12/30 14:00~17:00`. 자정을 넘기면 끝에 `다음 날`을 붙인다. */
export function periodLabel(startAt: string, endAt: string): string {
  const [start, end] = [startAt, endAt].map((value) => {
    const parts = Object.fromEntries(
      KOREA.formatToParts(new Date(value)).map(({ type, value }) => [type, value]),
    );
    return {
      weekday: parts.weekday,
      date: `${parts.month}/${parts.day}`,
      time: `${parts.hour}:${parts.minute}`,
    };
  });
  const nextDay = start.date === end.date ? "" : "다음 날 ";
  return `${start.weekday} ${start.date} ${start.time}~${nextDay}${end.time}`;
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
