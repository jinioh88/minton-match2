import { LEVELS, MAX_MEETUP_DAYS, type MeetupType, TYPES } from "@/features/meetup/meetup";
import type { SkillLevel } from "@/features/profile/profile";
import { addDays, isDay, koreaDay, weekdayOf } from "@/lib/korea-time";

/** 찾기의 조건. 주소에 담는다. */
export type Filter = {
  /** 하루면 `from`과 `to`가 같다. */
  date: { from: string; to: string } | null;
  areas: string[];
  levels: SkillLevel[];
  type: MeetupType | null;
  beginner: boolean;
  onlyForMe: boolean;
};

export const NO_FILTER: Filter = {
  date: null,
  areas: [],
  levels: [],
  type: null,
  beginner: false,
  onlyForMe: false,
};

const unique = <T,>(values: T[]) => [...new Set(values)];

/** 주소의 조건을 읽는다. 잘못된 조건과 지난 날짜는 뺀다. */
export function parseFilter(
  params: URLSearchParams,
  {
    today,
    isMember,
    knownAreas,
  }: { today: string; isMember: boolean; knownAreas?: ReadonlySet<string> },
): Filter {
  const type = params.get("type");
  const levels = LEVELS.filter((level) => params.getAll("level").includes(level));
  return {
    date: parseDate(params.get("date"), params.get("dateTo"), today),
    areas: unique(params.getAll("area")).filter((code) =>
      knownAreas ? knownAreas.has(code) : /^\d{5}$/.test(code),
    ),
    levels,
    type: type !== null && Object.hasOwn(TYPES, type) ? (type as MeetupType) : null,
    beginner: params.get("beginner") === "1",
    // 회원만 쓸 수 있고, 급수 조건과 함께 쓰지 않는다.
    onlyForMe: isMember && levels.length === 0 && params.get("mine") === "1",
  };
}

function parseDate(from: string | null, to: string | null, today: string): Filter["date"] {
  if (from === null || !isDay(from)) return null;
  const end = to !== null && isDay(to) && to > from ? to : from;
  const last = addDays(today, MAX_MEETUP_DAYS);
  if (end < today || from > last) return null;
  return { from: from < today ? today : from, to: end > last ? last : end };
}

/** 찾기의 주소. */
export function filterPath(filter: Filter): string {
  const params = new URLSearchParams();
  for (const code of filter.areas) params.append("area", code);
  if (filter.date) {
    params.set("date", filter.date.from);
    if (filter.date.to !== filter.date.from) params.set("dateTo", filter.date.to);
  }
  for (const level of filter.levels) params.append("level", level);
  if (filter.type) params.set("type", filter.type);
  if (filter.beginner) params.set("beginner", "1");
  if (filter.onlyForMe) params.set("mine", "1");
  return params.size > 0 ? `/?${params}` : "/";
}

function commonQuery(filter: Filter): URLSearchParams {
  const query = new URLSearchParams();
  for (const code of filter.areas) query.append("areaCodes", code);
  for (const level of filter.levels) query.append("skillLevels", level);
  if (filter.type) query.set("type", filter.type);
  if (filter.beginner) query.set("beginnerWelcome", "true");
  if (filter.onlyForMe) query.set("onlyForMe", "true");
  return query;
}

const withQuery = (path: string, query: URLSearchParams) =>
  query.size > 0 ? `${path}?${query}` : path;

export function listPath(filter: Filter): string {
  const query = commonQuery(filter);
  if (filter.date) {
    query.set("dateFrom", filter.date.from);
    query.set("dateTo", filter.date.to);
  }
  return withQuery("/api/meetups", query);
}

/** 달력의 점은 날짜를 뺀 나머지 조건을 따른다. */
export const calendarPath = (filter: Filter) =>
  withQuery("/api/meetups/calendar", commonQuery(filter));

export const isFiltered = (filter: Filter) => filterPath(filter) !== "/";

/** `조건` 창에서 고른 것의 수. */
export const detailCount = ({ levels, type, beginner }: Filter) =>
  [levels.length > 0, type !== null, beginner].filter(Boolean).length;

export const sameDate = (a: Filter["date"], b: Filter["date"]) =>
  a?.from === b?.from && a?.to === b?.to;

/** 그 모임과 같은 날, 같은 동네의 찾기. 날짜가 지났으면 동네만 고른다. */
export function similarPath(startAt: string, areaCode: string, today = koreaDay()): string {
  const day = koreaDay(startAt);
  const date = day < today ? null : { from: day, to: day };
  return filterPath({ ...NO_FILTER, areas: [areaCode], date });
}

/** 날짜 버튼이 고르는 날. 이번 주말은 다가오는 토요일과 일요일이고, 일요일이면 오늘만이다. */
export function quickDates(today: string) {
  const sunday = addDays(today, (7 - weekdayOf(today)) % 7);
  const saturday = addDays(sunday, -1);
  const tomorrow = addDays(today, 1);
  return [
    { label: "오늘", date: { from: today, to: today } },
    { label: "내일", date: { from: tomorrow, to: tomorrow } },
    { label: "이번 주말", date: { from: saturday < today ? today : saturday, to: sunday } },
  ];
}
