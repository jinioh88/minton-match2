import { execFileSync } from "node:child_process";
import { newMember } from "./helpers";

const API = "http://localhost:18081/api/v1";
const DAY = 24 * 60 * 60 * 1000;

const post = <T>(path: string, body: object, token?: string) =>
  call<T>("POST", path, token, body);

async function call<T>(method: string, path: string, token?: string, body?: object): Promise<T> {
  const response = await fetch(API + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token && { Authorization: `Bearer ${token}` }),
    },
    body: body && JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${path} ${response.status} ${await response.text()}`);
  const text = await response.text();
  return (text === "" ? null : JSON.parse(text)) as T;
}

/** 급수가 B인 회원. 화면을 거치지 않고 api로 가입한다. */
export async function newHost(profile: object = {}) {
  const { id, nickname } = newMember();
  const { signupToken } = await post<{ signupToken: string }>("/auth/social-login", {
    provider: "KAKAO",
    providerAccessToken: `fake-${id}`,
  });
  const { tokens } = await post<{ tokens: { accessToken: string } }>("/auth/signup", {
    signupToken,
    ageConfirmed: true,
    agreedTerms: [{ type: "TERMS_OF_SERVICE", version: "2026-12-01" }],
  });
  const { accessToken } = await post<{ accessToken: string }>(
    "/members/me/profile",
    { nickname, gender: "FEMALE", skillLevel: "B", areaCodes: ["11380"], ...profile },
    tokens.accessToken,
  );

  return {
    id,
    nickname,
    apply: (meetupId: number, message: string | null = null) =>
      post<{ applicationId: number }>(`/meetups/${meetupId}/applications`, { message }, accessToken),
    withdraw: (meetupId: number) =>
      call("DELETE", `/meetups/${meetupId}/applications/me`, accessToken),
    /** 기다리는 신청을 모두 승인한다. */
    async approveAll(meetupId: number) {
      const path = `/meetups/${meetupId}/applications`;
      const waiting = await call<{ applicationId: number }[]>("GET", path, accessToken);
      for (const { applicationId } of waiting) {
        await call("POST", `/applications/${applicationId}/approve`, accessToken);
      }
    },
    /** 지금 글을 읽어 그 위에 고친다. */
    async update(meetupId: number, changes: object) {
      const path = `/meetups/${meetupId}`;
      const { version } = await call<{ version: number }>("GET", path, accessToken);
      await call("PATCH", path, accessToken, { version, ...changes });
    },
    setLevel: (skillLevel: string) =>
      call("PATCH", "/members/me/profile", accessToken, { skillLevel }),
    close: (meetupId: number) => call("POST", `/meetups/${meetupId}/close`, accessToken),
    cancel: (meetupId: number) => call("POST", `/meetups/${meetupId}/cancel`, accessToken),
    /** 일주일 뒤 한국 시간 19시부터 22시까지의 글을 올린다. */
    async open(changes: object = {}) {
      const { meetupId } = await post<{ meetupId: number }>(
        "/meetups",
        {
          type: "PERSONAL",
          startAt: at(7, 10),
          endAt: at(7, 13),
          areaCode: "11380",
          placeName: "은평다목적체육관",
          slots: [
            { minSkillLevel: "BEGINNER", maxSkillLevel: "D", capacity: 2 },
            { minSkillLevel: "C", maxSkillLevel: "B", capacity: 4 },
          ],
          reservedMembers: [{ skillLevel: "C", count: 3 }],
          matchTypes: ["MIXED_DOUBLES"],
          feeWon: 12000,
          description: "셔틀콕은 준비해 둘게요.\n실내화를 꼭 챙겨 주세요.",
          ...changes,
        },
        accessToken,
      );
      return meetupId;
    },
  };
}

/** 며칠 뒤 그 시각(UTC). */
export function at(days: number, hour: number): string {
  const date = new Date(Date.now() + days * DAY);
  date.setUTCHours(hour, 0, 0, 0);
  return date.toISOString().replace(".000Z", "Z");
}

/** 몇 시간 뒤의 정각. */
export function soon(hours: number): string {
  const date = new Date(Date.now() + hours * 60 * 60 * 1000);
  date.setUTCMinutes(0, 0, 0);
  return date.toISOString().replace(".000Z", "Z");
}

/** `수 01/06`. 한국과 UTC의 날짜가 같은 시각에만 쓴다. */
export function dateLabel(instant: string): string {
  const [, month, day] = instant.slice(0, 10).split("-");
  return `${"일월화수목금토"[new Date(instant).getUTCDay()]} ${month}/${day}`;
}

/** 마감, 취소, 지난 시각은 api로 만들 수 없어 테스트용 DB(`e2e/api.sh`)의 값을 바꾼다. */
export function change(
  id: number,
  values: "status='CLOSED'" | "status='CANCELED'" | "started" | "ended",
) {
  const ago = (hours: number) => `now() - interval ${hours} hour`;
  const set =
    values === "started"
      ? `start_at = ${ago(1)}, status = 'OPEN'`
      : values === "ended"
        ? `start_at = ${ago(5)}, end_at = ${ago(2)}, status = 'CLOSED'`
        : values;
  execFileSync(
    "docker",
    [
      ...["exec", "minton-web-e2e-mysql", "mysql", "-uminton", "-plocal-e2e-only", "minton"],
      ...["-e", `update meetup set ${set} where id = ${Number(id)}`],
    ],
    { stdio: ["ignore", "ignore", "pipe"] },
  );
}
