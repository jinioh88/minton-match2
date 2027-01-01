import { expect, test } from "vitest";
import {
  calendarPath,
  detailCount,
  type Filter,
  filterPath,
  listPath,
  NO_FILTER,
  parseFilter,
  quickDates,
} from "./filter";

const TODAY = "2027-01-05"; // 화요일
const parse = (query: string, isMember = true) =>
  parseFilter(new URLSearchParams(query), {
    today: TODAY,
    isMember,
    knownAreas: new Set(["11380", "41281"]),
  });

const FULL: Filter = {
  date: { from: "2027-01-09", to: "2027-01-10" },
  areas: ["11380", "41281"],
  levels: ["C", "BEGINNER"],
  type: "CLUB_GUEST",
  beginner: true,
  onlyForMe: false,
};

test("주소에 담았다가 그대로 읽는다", () => {
  for (const filter of [FULL, NO_FILTER, { ...NO_FILTER, onlyForMe: true }]) {
    expect(parse(filterPath(filter).slice(2))).toEqual(filter);
  }
  expect(filterPath(NO_FILTER)).toBe("/");
});

test("잘못된 조건과 지난 날짜는 뺀다", () => {
  expect(
    parse("area=99999&area=abc&area=11380&area=11380&level=Z&type=toString&beginner=x&date=2027-02-30"),
  ).toEqual({ ...NO_FILTER, areas: ["11380"] });
  expect(parse("date=2027-01-04").date).toBeNull();
  expect(parse("date=2027-03-07").date).toBeNull();
  expect(parse("date=2027-03-06").date).toEqual({ from: "2027-03-06", to: "2027-03-06" });
  // 이미 시작한 기간은 오늘부터 본다.
  expect(parse("date=2027-01-03&dateTo=2027-01-06").date).toEqual({
    from: TODAY,
    to: "2027-01-06",
  });
});

test("내 급수만은 회원만 쓰고 급수 조건과 함께 쓰지 않는다", () => {
  expect(parse("mine=1").onlyForMe).toBe(true);
  expect(parse("mine=1", false).onlyForMe).toBe(false);
  expect(parse("mine=1&level=C").onlyForMe).toBe(false);
});

test("api에 보내는 값. 달력은 날짜만 뺀다", () => {
  const common =
    "areaCodes=11380&areaCodes=41281&skillLevels=C&skillLevels=BEGINNER&type=CLUB_GUEST&beginnerWelcome=true";
  expect(listPath(FULL)).toBe(
    `/api/meetups?${common}&dateFrom=2027-01-09&dateTo=2027-01-10`,
  );
  expect(calendarPath(FULL)).toBe(`/api/meetups/calendar?${common}`);
  expect(listPath(NO_FILTER)).toBe("/api/meetups");
  expect(listPath({ ...NO_FILTER, onlyForMe: true })).toBe("/api/meetups?onlyForMe=true");
  expect(detailCount(FULL)).toBe(3);
});

test.each([
  ["2027-01-05", "2027-01-09", "2027-01-10"],
  ["2027-01-09", "2027-01-09", "2027-01-10"],
  ["2027-01-10", "2027-01-10", "2027-01-10"],
  ["2026-12-31", "2027-01-02", "2027-01-03"],
])("%s의 이번 주말", (today, from, to) => {
  expect(quickDates(today)[2].date).toEqual({ from, to });
});
