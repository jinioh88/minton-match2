import { expect, test } from "vitest";
import { similarPath } from "@/features/find/filter";
import { changeNote, changesOf, type MeetupResponse, toMemberMeetup, toPublicMeetup } from "./meetup";
import {
  cancelMessage,
  isLate,
  leaveMessage,
  longDate,
  type MyMeetup,
  myMeetupTag,
  type Records,
  removedMessage,
  standingOf,
  startsSoon,
} from "./participation";

const TIME = { startAt: "2027-01-05T10:00:00Z", endAt: "2027-01-05T13:00:00Z" };
const BEFORE = Date.parse("2027-01-04T09:00:00Z");
const DURING = Date.parse(TIME.startAt);
const AFTER = Date.parse(TIME.endAt);

const records = (application: string | null, participation: string | null): Records => ({
  ...(application && { myApplication: { status: application } }),
  ...(participation && {
    myParticipation: { status: participation, lateCancellationFrom: "2027-01-04T10:00:00Z" },
  }),
});

test.each([
  // 명세의 상황표 일곱 가지
  ["PENDING", null, "pending"],
  ["APPROVED", "JOINED", "joined"],
  ["APPROVED", "CANCELED", "left"],
  ["PENDING", "CANCELED", "pending"],
  ["REJECTED", "CANCELED", "rejected"],
  ["APPROVED", "CANCELED_BY_HOST", "participationCanceledByHost"],
  ["CANCELED_BY_HOST", null, "applicationCanceledByHost"],
  // 그 밖
  [null, null, null],
  ["CANCELED", null, "withdrawn"],
  ["EXPIRED", null, "expired"],
  ["NEW_STATUS", null, "unknown"],
  ["APPROVED", "REMOVED_BY_HOST", "removed"],
  ["APPROVED", "NEW_STATUS", "unknown"],
  ["APPROVED", null, "unknown"],
  [null, "JOINED", "joined"],
])("신청 %s, 참가 %s이면 %s", (application, participation, standing) => {
  expect(standingOf(records(application, participation), TIME, BEFORE)).toBe(standing);
});

test("시작하고 끝난 뒤의 상태", () => {
  expect(standingOf(records("PENDING", null), TIME, DURING)).toBe("expired");
  expect(standingOf(records("APPROVED", "JOINED"), TIME, DURING)).toBe("playing");
  expect(standingOf(records("APPROVED", "JOINED"), TIME, AFTER)).toBe("played");
});

const MEETUP: MeetupResponse & { meetupId: number } = {
  ...TIME,
  meetupId: 1,
  type: "PERSONAL",
  status: "OPEN",
  area: { code: "11380", name: "은평구", sido: "서울특별시" },
  placeName: "체육관",
  slots: [],
  composition: [],
};

test("내가 연 모임의 태그는 위의 것이 우선이다", () => {
  const tag = (status: string, pending: number | null, now: number) =>
    myMeetupTag(
      { meetup: { ...MEETUP, status }, roles: ["HOST"], pendingApplicationCount: pending },
      now,
    ).label;
  expect(tag("CANCELED", 3, AFTER)).toBe("취소한 모임");
  expect(tag("CLOSED", 3, AFTER)).toBe("내가 연 모임");
  expect(tag("CLOSED", 3, DURING)).toBe("진행 중");
  expect(tag("CLOSED", 3, BEFORE)).toBe("확인할 신청 3건");
  expect(tag("CLOSED", 0, BEFORE)).toBe("모집 마감");
  expect(tag("OPEN", null, BEFORE)).toBe("모집 중");
});

test("신청하거나 참가한 모임의 태그는 내 상태다", () => {
  const item = (found: Records): MyMeetup => ({ meetup: MEETUP, roles: ["APPLICANT"], ...found });
  expect(myMeetupTag(item(records("APPROVED", "JOINED")), BEFORE)).toEqual({
    label: "참가 확정",
    kind: "done",
  });
  expect(myMeetupTag(item(records("REJECTED", null)), BEFORE).kind).toBe("negative");
  expect(myMeetupTag(item({}), BEFORE).label).toBe("상태를 확인할 수 없어요");
});

test("더해지는 값이 없는 응답도 읽고 모르는 겹침은 알리지 않는다", () => {
  const meetup = toMemberMeetup(MEETUP);
  expect(meetup).toMatchObject({ standing: null, hosting: false, conflict: null, lateFrom: null });
  const conflict = (kind: string) =>
    toMemberMeetup({ ...MEETUP, scheduleConflict: { kind, meetupId: 7 } }).conflict;
  expect(conflict("NONE")).toBeNull();
  expect(conflict("NEW")).toBeNull();
  expect(conflict("APPLIED")).toEqual({ message: "같은 시간에 신청한 모임이 있어요", meetupId: 7 });
  expect(conflict("GOING")?.message).toBe("같은 시간에 가기로 한 모임이 있어요");
  // 마감한 글은 이유가 `HOST`가 아니어도 주최자를 알아본다.
  expect(toMemberMeetup({ ...MEETUP, pendingApplicationCount: 0 }).hosting).toBe(true);
});

test("비회원에게 내려보내는 내용에는 누구의 기록도 없다", () => {
  const body = {
    ...MEETUP,
    ...CHANGED,
    version: 3,
    reservedMembers: [{ skillLevel: "C" as const, count: 2 }],
    pendingApplicationCount: 3,
    scheduleConflict: { kind: "GOING", meetupId: 7 },
  };
  expect(JSON.stringify(toPublicMeetup(body))).toBe(JSON.stringify(toPublicMeetup(MEETUP)));
});

const CHANGED: Records = {
  myApplication: {
    status: "APPROVED",
    appliedSnapshot: {
      ...MEETUP,
      startAt: "2027-01-04T10:00:00Z",
      endAt: "2027-01-04T13:00:00Z",
      placeName: "옛 체육관",
      feeWon: 0,
    },
    changedSinceApplied: ["START_AT", "END_AT", "PLACE_NAME", "FEE_WON", "NEW_FIELD"],
  },
  myParticipation: {
    status: "JOINED",
    lateCancellationFrom: "2027-01-04T10:00:00Z",
    lateCancellationExempt: true,
  },
};

test("바뀐 것은 신청할 때와 지금의 값을 함께 보여준다", () => {
  const changes = changesOf(CHANGED, MEETUP, "joined");
  expect(changes).toEqual([
    { label: "일시", before: "월 01/04 19:00~22:00", now: "화 01/05 19:00~22:00" },
    { label: "장소", before: "은평구 옛 체육관", now: "은평구 체육관" },
    { label: "참가비", before: "무료", now: "참가비 미입력" },
  ]);
  expect(changeNote(changes)).toBe("일시, 장소와 참가비가 바뀌었어요");
  expect(changeNote(changes.slice(0, 2))).toBe("일시와 장소가 바뀌었어요");
  expect(changeNote(changes.slice(2))).toBe("참가비가 바뀌었어요");
  expect(changeNote([])).toBeNull();
  // 시작했거나 끝난 일이면 보여주지 않고, 값이 없는 응답도 읽는다.
  for (const standing of ["playing", "left", "removed"] as const) {
    expect(changesOf(CHANGED, MEETUP, standing)).toEqual([]);
  }
  expect(changesOf(records("PENDING", null), MEETUP, "pending")).toEqual([]);
});

test("내보내진 이유를 알리고 모르는 이유는 적지 않는다", () => {
  const removed = (removalReason?: string) =>
    toMemberMeetup({
      ...MEETUP,
      myApplication: { status: "APPROVED" },
      myParticipation: {
        status: "REMOVED_BY_HOST",
        lateCancellationFrom: "2027-01-04T10:00:00Z",
        removalReason,
      },
    }).removalReason;
  expect(removedMessage(removed("PLAN_CHANGED"))).toBe(
    "이유: 모임 계획이 바뀌었어요. 내 취소나 노쇼 기록에는 남지 않아요",
  );
  expect(removedMessage(removed("NEW"))).toBe("내 취소나 노쇼 기록에는 남지 않아요");
  expect(removed()).toBeNull();
});

test("늦은 취소와 마감에 따라 안내가 달라진다", () => {
  const from = "2027-01-04T10:00:00Z";
  expect(isLate(from, Date.parse(from) - 1)).toBe(false);
  expect(isLate(from, Date.parse(from))).toBe(true);
  expect(startsSoon(TIME.startAt, BEFORE)).toBe(false);
  expect(startsSoon(TIME.startAt, Date.parse(from))).toBe(true);
  expect(leaveMessage(true, false)).toBe(
    "지금 취소하면 늦은 취소로 기록되지 않아요. 자리는 다른 사람에게 열려요",
  );
  expect(leaveMessage(false, true)).toBe(
    "시작까지 24시간이 남지 않아 늦은 취소로 기록돼요. 모집이 마감돼 다시 신청할 수 없어요",
  );
  expect(leaveMessage(true, true, true)).toBe(
    "일시나 장소가 바뀐 모임이라 늦은 취소로 기록되지 않아요. 자리는 다른 사람에게 열려요",
  );
});

test("모임을 취소하기 전에 0명인 것은 뺀다", () => {
  expect(cancelMessage(0, 0)).toBe("되돌릴 수 없어요");
  expect(cancelMessage(2, 3)).toContain("기다리는 신청 2건과 참가자 3명도");
  expect(cancelMessage(0, 3)).toContain("되돌릴 수 없어요. 참가자 3명도");
});

test("비슷한 모임은 같은 날과 동네이고 지난 날이면 동네만이다", () => {
  // 한국 시간으로는 1월 6일이다.
  const startAt = "2027-01-05T15:30:00Z";
  expect(similarPath(startAt, "11380", "2027-01-06")).toBe("/?area=11380&date=2027-01-06");
  expect(similarPath(startAt, "11380", "2027-01-07")).toBe("/?area=11380");
  expect(longDate(startAt)).toBe("2027년 1월 6일");
});
