import { render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { periodLabel } from "@/lib/korea-time";
import { getPublicMeetup, listOpenMeetupIds } from "@/server/meetup";
import { GradeLine } from "./GradeLine";
import {
  blockedReason,
  type MeetupResponse,
  previewOf,
  slotNote,
  toCard,
  toMemberMeetup,
  toPublicMeetup,
} from "./meetup";
import { MeetupCard } from "./MeetupCard";
import { SlotRow } from "./SlotRow";

const RESPONSE: MeetupResponse = {
  type: "CLUB_GUEST",
  status: "OPEN",
  startAt: "2026-12-30T05:00:00Z",
  endAt: "2026-12-30T08:00:00Z",
  area: { code: "41281", name: "덕양구", sido: "경기도 고양시" },
  placeName: "어울림누리",
  slots: [
    { minSkillLevel: "BEGINNER", maxSkillLevel: "BEGINNER", capacity: 2, seatsLeft: 0 },
    { minSkillLevel: "C", maxSkillLevel: "B", capacity: 4, seatsLeft: 2 },
  ],
  composition: [
    { skillLevel: "C", count: 3 },
    { skillLevel: "B", count: 1 },
  ],
};

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"], now: new Date("2026-12-30T04:59:00Z") });
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

test("일시는 한국 시간이고 자정을 넘기면 다음 날을 붙인다", () => {
  expect(periodLabel("2026-12-30T05:00:00Z", "2026-12-30T08:00:00Z")).toBe("수 12/30 14:00~17:00");
  expect(periodLabel("2026-12-30T15:00:00Z", "2026-12-30T17:00:00Z")).toBe("목 12/31 00:00~02:00");
  expect(periodLabel("2026-12-31T13:00:00Z", "2026-12-31T15:00:00Z")).toBe(
    "목 12/31 22:00~다음 날 00:00",
  );
});

test("참가비는 무료와 적지 않은 것을 구분한다", () => {
  const fee = (feeWon?: number | null) => toPublicMeetup({ ...RESPONSE, feeWon }).conditions;
  expect(fee(0)).toBe("모임 게스트 · 무료 · 성별 무관");
  expect(fee(null)).toContain("참가비 미입력");
  expect(fee(undefined)).toContain("참가비 미입력");
  expect(fee(12000)).toContain("12,000원");
});

test("사람을 알 수 있는 값은 담지 않는다", () => {
  const body = { ...RESPONSE, host: { nickname: "주최자", skillLevel: "A" } };
  expect(JSON.stringify(toPublicMeetup(body))).not.toContain("주최자");
});

test("모르는 상태는 마감으로 본다", () => {
  expect(toPublicMeetup({ ...RESPONSE, status: "HIDDEN" }).status).toBe("CLOSED");
});

test("시작 시각이 되면 api가 모집 중이라고 해도 마감으로 본다", () => {
  expect(toPublicMeetup(RESPONSE).status).toBe("OPEN");
  vi.setSystemTime(new Date(RESPONSE.startAt));
  expect(toPublicMeetup(RESPONSE).status).toBe("CLOSED");
});

test("사이트맵의 목록은 끝까지 읽고, 하나라도 읽지 못하면 비우지 않고 실패한다", async () => {
  const pages: Record<string, () => Response> = {
    first: () => Response.json({ items: [{ ...RESPONSE, meetupId: 1 }], nextCursor: "a+b" }),
    "a+b": () =>
      Response.json({
        items: [1, 2].map((meetupId) => ({ ...RESPONSE, meetupId })),
        nextCursor: null,
      }),
  };
  vi.stubGlobal("fetch", async (url: string) =>
    pages[new URL(url).searchParams.get("cursor") ?? "first"](),
  );
  expect(await listOpenMeetupIds()).toEqual([1, 2]);

  pages["a+b"] = () => Response.json({ code: "INTERNAL_ERROR" }, { status: 500 });
  expect(await listOpenMeetupIds()).toBeNull();
});

test("취소된 글은 미리보기의 제목에서 알 수 있다", () => {
  const canceled = previewOf(toPublicMeetup({ ...RESPONSE, status: "CANCELED" }));
  expect(canceled.title).toBe("[취소] 수 12/30 14:00~17:00 고양시 덕양구 어울림누리");
});

test("급수 줄은 높은 급수부터 하나로 읽히고 많으면 묶는다", () => {
  const { composition, slots } = toPublicMeetup(RESPONSE);
  const { rerender } = render(<GradeLine composition={composition} slots={slots} />);
  expect(screen.getAllByRole("img")).toHaveLength(1);
  expect(screen.getByRole("img")).toHaveAccessibleName("B 1명, C 3명, 빈자리 2개");
  expect(screen.getAllByText("C")).toHaveLength(3);

  rerender(<GradeLine composition={[{ level: "C", count: 13 }]} slots={slots} />);
  expect(screen.getAllByText("C")).toHaveLength(1);
  expect(screen.getByText("×13")).toBeInTheDocument();
});

test("자리가 없는 구간은 마감이다", () => {
  const [high, low] = toPublicMeetup(RESPONSE).slots;
  render(
    <ul>
      <SlotRow slot={high} />
      <SlotRow slot={low} />
    </ul>,
  );
  const rows = screen.getAllByRole("listitem");
  expect(rows[0]).toHaveTextContent("B~C 4명 모집 2자리");
  expect(rows[1]).toHaveTextContent("초심 2명 모집 마감");
});

test("공유 페이지는 토큰 없이 읽고 잘못된 번호는 보내지 않는다", async () => {
  const fetchMock = vi.fn<(url: string, init: RequestInit) => Promise<Response>>(async () =>
    Response.json(RESPONSE),
  );
  vi.stubGlobal("fetch", fetchMock);

  expect((await getPublicMeetup("12")).kind).toBe("found");
  expect(fetchMock.mock.calls[0][0]).toMatch(/\/api\/v1\/meetups\/12$/);
  expect(new Headers(fetchMock.mock.calls[0][1].headers).has("Authorization")).toBe(false);

  for (const id of ["0", "-1", "abc", "1/../2", "9".repeat(19)]) {
    expect((await getPublicMeetup(id)).kind).toBe("notFound");
  }
  expect(fetchMock).toHaveBeenCalledTimes(1);
});

const MEMBER: MeetupResponse = {
  ...RESPONSE,
  meetupId: 7,
  beginnerSeatsLeft: 0,
  forMe: true,
  host: { nickname: "주최자" },
  myEligibility: { applicable: true },
  slots: [
    { ...RESPONSE.slots[0], forMe: false, myLevelInRange: false },
    { ...RESPONSE.slots[1], forMe: true, myLevelInRange: true },
  ],
};

test("카드는 하나의 링크로 읽히고 태그는 내 자리가 우선이다", () => {
  const { rerender } = render(<MeetupCard card={toCard(MEMBER)} href="/m/7" />);
  expect(screen.getByRole("link")).toHaveAttribute("href", "/m/7");
  expect(screen.getByRole("link")).toHaveAccessibleName(
    /14:00~17:00.*내 급수 자리.*어울림누리.*B 1명, C 3명, 빈자리 2개.*B~C 2자리 · 초심 마감/,
  );

  const beginner = { ...MEMBER, beginnerSeatsLeft: 1 };
  rerender(<MeetupCard card={toCard(beginner)} />);
  expect(screen.queryByText("초보 환영")).toBeNull();
  rerender(<MeetupCard card={toCard({ ...beginner, forMe: null })} />);
  expect(screen.getByText("초보 환영")).toBeVisible();
  rerender(<MeetupCard card={toCard({ ...MEMBER, forMe: null })} />);
  expect(screen.queryByText("초보 환영")).toBeNull();
  expect(screen.queryByRole("link")).toBeNull();
});

test("노란색은 내가 갈 수 있는 자리에만 나온다", () => {
  const meetup = toMemberMeetup(MEMBER);
  const { container } = render(
    <>
      <GradeLine composition={meetup.composition} slots={meetup.slots} />
      <ul>
        {meetup.slots.map((slot) => (
          <SlotRow key={slot.label} slot={slot} />
        ))}
      </ul>
    </>,
  );
  expect(container.querySelectorAll("[class*=myVacancy]")).toHaveLength(2);
  expect(container.querySelectorAll("[class*=mySlot]")).toHaveLength(1);
  expect(screen.getAllByText("내 급수")).toHaveLength(1);
});

test.each([
  ["HOST", "내가 연 모임이에요", null],
  ["NO_SLOT_FOR_MY_LEVEL", "C 급수는 모집하지 않아요", null],
  ["GENDER_NOT_MATCHED", "여성만 신청할 수 있어요", "성별 조건이 맞지 않아요"],
  ["SLOT_FULL", "B~C 자리가 모두 찼어요", "자리가 찼어요"],
  ["NEW_REASON", "지금은 신청할 수 없어요", null],
])("신청할 수 없는 이유 %s", (reason, label, note) => {
  const [, slot] = MEMBER.slots;
  const meetup = toMemberMeetup({
    ...MEMBER,
    genderCondition: "FEMALE_ONLY",
    slots: [{ ...slot, forMe: false, seatsLeft: reason === "SLOT_FULL" ? 0 : 2 }],
    myEligibility: { applicable: false, reason },
  });
  expect(blockedReason(meetup, "C")).toBe(label);
  expect(slotNote(meetup, meetup.slots[0])).toBe(note);
});

test("신청할 수 있는지 오지 않으면 신청할 수 없는 것으로 본다", () => {
  expect(blockedReason(toMemberMeetup(MEMBER), "C")).toBeNull();
  expect(blockedReason(toMemberMeetup({ ...MEMBER, myEligibility: undefined }), "C")).toBe(
    "지금은 신청할 수 없어요",
  );
});
