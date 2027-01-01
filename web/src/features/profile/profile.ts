import type { Grade } from "@/components/GradeBadge";

export type SkillLevel = "BEGINNER" | "D" | "C" | "B" | "A" | "S";
export type Gender = "FEMALE" | "MALE";
export type Area = { code: string; name: string; sido: string };

/** 내 프로필(명세의 `MyProfile`) 가운데 화면에서 쓰는 것. */
export type Member = {
  memberId: number;
  status: "PROFILE_REQUIRED" | "ACTIVE";
  nickname: string | null;
  gender: Gender | null;
  skillLevel: SkillLevel | null;
  areas: Area[];
  careerMonths: number | null;
  lessonMonths: number | null;
  introduction: string | null;
  joinedAt: string;
  optionalInfoConsent: { version: string; agreedAt: string } | null;
};

/** 가입을 마친 회원. */
export type Profile = Member & {
  status: "ACTIVE";
  nickname: string;
  gender: Gender;
  skillLevel: SkillLevel;
};

export type ProfileInput = Pick<
  Profile,
  "nickname" | "gender" | "skillLevel" | "careerMonths" | "lessonMonths" | "introduction"
> & { areaCodes: string[] };

export const GENDERS: Record<Gender, string> = { FEMALE: "여성", MALE: "남성" };

export const MAX_AREAS = 3;
export const MAX_NICKNAME = 12;
export const MAX_INTRODUCTION = 300;
const MAX_MONTHS = 720;

/** 선택 정보 안내문의 시행일. `OptionalNotice`의 문구를 바꾸면 함께 바꾼다. 지금 값은 개발용이다. */
export const OPTIONAL_INFO_VERSION = "2026-12-01";

export const gradeOf = (level: SkillLevel) => level.toLowerCase() as Grade;
export const levelLabel = (level: SkillLevel) => (level === "BEGINNER" ? "초심" : level);

/** `강남구`, `고양시 덕양구`처럼 어느 시인지 알 수 있는 이름. */
export const areaLabel = ({ sido, name }: Area) =>
  [...sido.split(" ").slice(1), name].join(" ");

/** 닉네임 형식이 틀렸으면 이유를 돌려준다. */
export function nicknameError(nickname: string): string | null {
  if (nickname === "") return "닉네임을 적어 주세요";
  if (!/^[가-힣ㄱ-ㅎㅏ-ㅣa-zA-Z0-9]+$/.test(nickname)) return "한글, 영문, 숫자만 쓸 수 있어요";
  if (nickname.length < 2 || nickname.length > MAX_NICKNAME) {
    return `닉네임은 2~${MAX_NICKNAME}자로 적어 주세요`;
  }
  return null;
}

/** 화면에 적은 년과 개월. */
export type Period = { years: string; months: string };

export const toPeriod = (months: number | null): Period =>
  months === null
    ? { years: "", months: "" }
    : { years: String(Math.floor(months / 12)), months: String(months % 12) };

/** 년과 개월을 합친다. 둘 다 비었으면 `null`이다. */
export function parsePeriod({ years, months }: Period): { value: number | null; error?: string } {
  if (years === "" && months === "") return { value: null };
  if (!/^\d*$/.test(years) || !/^\d*$/.test(months)) {
    return { value: null, error: "숫자로 적어 주세요" };
  }
  if (Number(months) > 11) return { value: null, error: "개월은 0~11로 적어 주세요" };
  const value = Number(years) * 12 + Number(months);
  return value > MAX_MONTHS
    ? { value: null, error: `${MAX_MONTHS / 12}년까지 적을 수 있어요` }
    : { value };
}

export function formatPeriod(months: number): string {
  const years = Math.floor(months / 12);
  const rest = months % 12;
  if (years === 0) return `${rest}개월`;
  return rest === 0 ? `${years}년` : `${years}년 ${rest}개월`;
}

/** 바뀐 항목만 담는다. 비운 선택 항목은 `null`로 보내야 지워진다. */
export function changesFrom(before: Profile, input: ProfileInput): Partial<ProfileInput> {
  const { areaCodes, ...rest } = input;
  const changes: Partial<ProfileInput> = Object.fromEntries(
    Object.entries(rest).filter(([key, value]) => before[key as keyof typeof rest] !== value),
  );
  const codes = before.areas.map(({ code }) => code);
  if (codes.length !== areaCodes.length || codes.some((code) => !areaCodes.includes(code))) {
    changes.areaCodes = areaCodes;
  }
  return changes;
}

/** 선택 정보를 새로 적거나 고치는지. 지우기만 할 때는 동의가 필요 없다. */
export const writesOptionalInfo = (changes: Partial<ProfileInput>) =>
  [changes.careerMonths, changes.lessonMonths, changes.introduction].some(
    (value) => value !== undefined && value !== null,
  );
