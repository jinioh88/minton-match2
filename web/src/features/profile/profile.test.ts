import { expect, test } from "vitest";
import {
  areaLabel,
  changesFrom,
  formatPeriod,
  nicknameError,
  parsePeriod,
  type Profile,
  toPeriod,
  writesOptionalInfo,
} from "./profile";

const profile: Profile = {
  memberId: 1,
  status: "ACTIVE",
  nickname: "셔틀콕",
  gender: "FEMALE",
  skillLevel: "C",
  areas: [{ code: "11680", name: "강남구", sido: "서울특별시" }],
  careerMonths: 30,
  lessonMonths: null,
  introduction: "안녕하세요",
  joinedAt: "2026-12-29T00:00:00Z",
  optionalInfoConsent: null,
};
const same = {
  nickname: "셔틀콕",
  gender: "FEMALE",
  skillLevel: "C",
  areaCodes: ["11680"],
  careerMonths: 30,
  lessonMonths: null,
  introduction: "안녕하세요",
} as const;

test("바뀐 항목만 담고, 비운 선택 항목은 null로 담는다", () => {
  expect(changesFrom(profile, { ...same, areaCodes: ["11680"] })).toEqual({});
  expect(
    changesFrom(profile, { ...same, skillLevel: "B", introduction: null, areaCodes: ["11740"] }),
  ).toEqual({ skillLevel: "B", introduction: null, areaCodes: ["11740"] });
});

test("선택 정보를 지우기만 하면 동의가 필요 없다", () => {
  expect(writesOptionalInfo({ introduction: null })).toBe(false);
  expect(writesOptionalInfo({ nickname: "새이름" })).toBe(false);
  expect(writesOptionalInfo({ lessonMonths: 0 })).toBe(true);
});

test("년과 개월을 개월 수로 바꾼다", () => {
  expect(parsePeriod({ years: "", months: "" })).toEqual({ value: null });
  expect(parsePeriod({ years: "2", months: "6" })).toEqual({ value: 30 });
  expect(parsePeriod({ years: "", months: "0" })).toEqual({ value: 0 });
  expect(parsePeriod({ years: "1", months: "12" }).error).toBeDefined();
  expect(parsePeriod({ years: "60", months: "0" })).toEqual({ value: 720 });
  expect(parsePeriod({ years: "60", months: "1" }).error).toBeDefined();
  expect(parsePeriod(toPeriod(30))).toEqual({ value: 30 });
  expect([5, 24, 30].map(formatPeriod)).toEqual(["5개월", "2년", "2년 6개월"]);
});

test.each([
  ["", "닉네임을 적어 주세요"],
  ["가", "닉네임은 2~12자로 적어 주세요"],
  ["가 나", "한글, 영문, 숫자만 쓸 수 있어요"],
  ["셔틀Cock1", null],
])("닉네임 %j", (nickname, error) => {
  expect(nicknameError(nickname)).toBe(error);
});

test("고양시의 구에는 시 이름을 붙인다", () => {
  expect(areaLabel(profile.areas[0])).toBe("강남구");
  expect(areaLabel({ code: "41281", name: "덕양구", sido: "경기도 고양시" })).toBe("고양시 덕양구");
});
