import type { Area, Gender, SkillLevel } from "@/features/profile/profile";
import { koreaDay } from "@/lib/korea-time";
import type { CardResponse, SlotResponse } from "./meetup";

/** 주최자에게 남기는 한마디의 길이. */
export const MAX_MESSAGE = 200;
const LATE_WINDOW = 24 * 60 * 60 * 1000;

/** 주최자가 고르고 내보내진 사람에게도 보이는 이유. */
export const REMOVAL_REASONS = {
  SKILL_MISMATCH: "급수가 맞지 않아요",
  NO_CONTACT: "연락이 되지 않아요",
  PLAN_CHANGED: "모임 계획이 바뀌었어요",
  OTHER: "그 밖의 이유",
};
export type RemovalReason = keyof typeof REMOVAL_REASONS;

/** 내가 신청할 때의 일시, 장소, 참가비. */
export type AppliedSnapshot = {
  startAt: string;
  endAt: string;
  area: Area;
  placeName: string;
  feeWon?: number | null;
};

/** 명세의 `MyApplication`과 `MyParticipation` 가운데 여기서 읽는 것. */
export type Records = {
  myApplication?: {
    status: string;
    appliedSnapshot?: AppliedSnapshot;
    changedSinceApplied?: string[];
  } | null;
  myParticipation?: {
    status: string;
    lateCancellationFrom: string;
    lateCancellationExempt?: boolean;
    removalReason?: string;
  } | null;
};

/** 명세의 `ApplicantView`. 주최자만 본다. */
export type Applicant = {
  applicationId: number;
  nickname: string;
  gender: Gender;
  appliedSkillLevel: SkillLevel;
  currentSkillLevel: SkillLevel;
  skillLevelUpdatedAt?: string | null;
  slot: SlotResponse;
  message?: string | null;
  careerMonths?: number | null;
  lessonMonths?: number | null;
  introduction?: string | null;
  stats: {
    participationCount: number;
    noShowCount: number;
    playedTogetherCount: number;
    firstTime: boolean;
    joinedAt: string;
  };
};

/** 명세의 `ParticipantView`. 주최자만 본다. */
export type Participant = {
  participantId: number;
  status: string;
  nickname: string;
  skillLevel: SkillLevel;
  lateCancellation?: boolean;
  removalReason?: string;
};

/** 명세의 `MyMeetupItem`. */
export type MyMeetup = Records & {
  meetup: CardResponse & { meetupId: number };
  roles: string[];
  pendingApplicationCount?: number | null;
};

type Tag = { label: string; kind: "basic" | "done" | "negative" };
type Text = { tag: Tag; title?: string; message?: string };

const basic = (label: string): Tag => ({ label, kind: "basic" });
const negative = (label: string): Tag => ({ label, kind: "negative" });
const HOST_CANCELED = {
  tag: negative("취소된 모임"),
  title: "주최자가 모임을 취소했어요",
};

/** 내 신청이나 참가의 상태. 제목이 없으면 처음 보는 사람과 같은 화면을 보여준다. */
export const STANDINGS = {
  pending: {
    tag: basic("승인 대기"),
    title: "승인을 기다리고 있어요",
    message: "결과는 내 모임에서 볼 수 있어요. 승인 전에는 자유롭게 취소할 수 있어요",
  },
  rejected: {
    tag: negative("함께하지 못해요"),
    title: "이번에는 함께하지 못해요",
    message: "다른 모임에서 함께 칠 사람을 찾아보세요",
  },
  expired: {
    tag: basic("기간이 지났어요"),
    title: "신청 기간이 지났어요",
    message: "모임이 시작될 때까지 승인되지 않았어요",
  },
  withdrawn: { tag: basic("신청 취소함") },
  applicationCanceledByHost: HOST_CANCELED,
  joined: {
    tag: { label: "참가 확정", kind: "done" },
    title: "참가가 확정됐어요",
    message: "시간과 장소를 확인해 주세요",
  },
  playing: {
    tag: basic("진행 중"),
    title: "모임이 진행 중이에요",
    message: "시작한 모임은 취소할 수 없어요",
  },
  played: { tag: basic("참가한 모임"), title: "참가한 모임이에요" },
  left: { tag: basic("참가 취소함") },
  participationCanceledByHost: { ...HOST_CANCELED, message: "내 취소 기록에는 남지 않아요" },
  removed: { tag: negative("참가 제외됨"), title: "주최자가 참가를 취소했어요" },
  unknown: { tag: basic("상태를 확인할 수 없어요"), title: "상태를 확인할 수 없어요" },
} satisfies Record<string, Text>;

export type Standing = keyof typeof STANDINGS;

export const standingText = (standing: Standing): Text => STANDINGS[standing];

/**
 * 신청과 참가 기록에서 내 상태를 정한다. 기록이 없으면 `null`이다.
 *
 * 취소하고 다시 신청하면 옛 참가 기록이 새 신청과 함께 온다. 승인되지 않은 신청은 참가로
 * 이어지지 않았으므로 그 신청이 가장 나중 일이다.
 */
export function standingOf(
  { myApplication: application, myParticipation: participation }: Records,
  { startAt, endAt }: { startAt: string; endAt: string },
  now = Date.now(),
): Standing | null {
  if (!application && !participation) return null;
  const started = now >= Date.parse(startAt);
  if (application && application.status !== "APPROVED") {
    switch (application.status) {
      case "PENDING":
        // api가 1분마다 만료시키므로 시작 직후에는 아직 기다리는 중으로 온다.
        return started ? "expired" : "pending";
      case "REJECTED":
        return "rejected";
      case "EXPIRED":
        return "expired";
      case "CANCELED":
        return "withdrawn";
      case "CANCELED_BY_HOST":
        return "applicationCanceledByHost";
      default:
        return "unknown";
    }
  }
  switch (participation?.status) {
    case "JOINED":
      return !started ? "joined" : now < Date.parse(endAt) ? "playing" : "played";
    case "CANCELED":
      return "left";
    case "CANCELED_BY_HOST":
      return "participationCanceledByHost";
    case "REMOVED_BY_HOST":
      return "removed";
    default:
      return "unknown";
  }
}

/** 내 모임의 카드에 붙는 태그. 내가 연 모임은 하나만 보여주고 위의 것이 우선이다. */
export function myMeetupTag(item: MyMeetup, now = Date.now()): Tag {
  const { meetup, roles } = item;
  if (!roles.includes("HOST")) return standingText(standingOf(item, meetup, now) ?? "unknown").tag;
  const pending = item.pendingApplicationCount ?? 0;
  if (meetup.status === "CANCELED") return basic("취소한 모임");
  if (now >= Date.parse(meetup.endAt)) return basic("내가 연 모임");
  if (now >= Date.parse(meetup.startAt)) return basic("진행 중");
  if (pending > 0) return basic(`확인할 신청 ${pending}건`);
  return basic(meetup.status === "OPEN" ? "모집 중" : "모집 마감");
}

/** 지금 취소하면 늦은 취소인지. */
export const isLate = (lateFrom: string, now = Date.now()) => now >= Date.parse(lateFrom);

/** 지금 신청해 승인되면 바로 늦은 취소가 되는 때인지. */
export const startsSoon = (startAt: string, now = Date.now()) =>
  Date.parse(startAt) - now <= LATE_WINDOW;

export const hasStarted = (startAt: string, now = Date.now()) => now >= Date.parse(startAt);

const NO_REAPPLY = "모집이 마감돼 다시 신청할 수 없어요";

export const withdrawMessage = (open: boolean) =>
  open ? "자리가 남아 있으면 다시 신청할 수 있어요" : NO_REAPPLY;

export const leaveMessage = (open: boolean, late: boolean, exempt = false) =>
  [
    exempt
      ? "일시나 장소가 바뀐 모임이라 늦은 취소로 기록되지 않아요."
      : late
        ? "시작까지 24시간이 남지 않아 늦은 취소로 기록돼요."
        : "지금 취소하면 늦은 취소로 기록되지 않아요.",
    open ? "자리는 다른 사람에게 열려요" : NO_REAPPLY,
  ].join(" ");

/** 내보내진 사람에게 보여준다. 모르는 이유는 적지 않는다. */
export const removedMessage = (reason: string | null) =>
  `${reason === null ? "" : `이유: ${reason}. `}내 취소나 노쇼 기록에는 남지 않아요`;

/** `기다리는 신청자 2명과 참가자 3명`. 0명인 쪽은 뺀다. */
export const peopleLabel = (applicants: number, participants: number) =>
  [
    ...(applicants > 0 ? [`기다리는 신청자 ${applicants}명`] : []),
    ...(participants > 0 ? [`참가자 ${participants}명`] : []),
  ].join("과 ");

/** 모임을 취소하기 전에 함께 취소되는 사람을 알린다. */
export function cancelMessage(applicants: number, participants: number): string {
  const affected = [
    ...(applicants > 0 ? [`기다리는 신청 ${applicants}건`] : []),
    ...(participants > 0 ? [`참가자 ${participants}명`] : []),
  ].join("과 ");
  return affected === ""
    ? "되돌릴 수 없어요"
    : `되돌릴 수 없어요. ${affected}도 함께 취소되고, 상대의 내 모임에 취소된 모임으로 표시돼요`;
}

/** `2026년 12월 20일` */
export function longDate(instant: string): string {
  const [year, month, day] = koreaDay(instant).split("-").map(Number);
  return `${year}년 ${month}월 ${day}일`;
}
