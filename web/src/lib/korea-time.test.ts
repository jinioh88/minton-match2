import { expect, test } from "vitest";
import { addDays, instantOf, isDay, koreaDay, koreaMinutes, weekdayLabel } from "./korea-time";

test("한국 날짜와 시각은 컴퓨터의 시간대와 상관없다", () => {
  expect(koreaDay("2026-12-31T14:59:00Z")).toBe("2026-12-31");
  expect(koreaDay("2026-12-31T15:00:00Z")).toBe("2027-01-01");
  expect(koreaMinutes("2026-12-31T15:30:00Z")).toBe(30);
  expect(weekdayLabel("2027-01-01")).toBe("금");
});

test("고른 시각을 UTC로 바꾸고 자정을 넘긴 분도 받는다", () => {
  expect(instantOf("2027-01-01", 0)).toBe("2026-12-31T15:00:00Z");
  expect(instantOf("2027-01-01", 25 * 60)).toBe("2027-01-01T16:00:00Z");
});

test("없는 날짜를 구분한다", () => {
  expect(addDays("2026-12-31", 1)).toBe("2027-01-01");
  for (const value of ["2027-02-30", "2027-13-01", "2027-1-1", "abc", ""]) {
    expect(isDay(value), value).toBe(false);
  }
  expect(isDay("2028-02-29")).toBe(true);
});
