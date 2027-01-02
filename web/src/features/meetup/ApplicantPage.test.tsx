import { render, screen } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { ApplicantPage } from "./ApplicantPage";

const management = vi.hoisted(() => ({ slots: [] as object[] }));

vi.mock("next/navigation", () => ({ useRouter: () => ({}) }));
vi.mock("@/components/AppToast", () => ({ useToast: () => () => {}, ToastSlot: () => null }));
vi.mock("@/features/auth/MemberGate", () => ({
  MemberGate: ({ children }: { children: () => React.ReactNode }) => children(),
}));
vi.mock("./use-meetup-action", () => ({ useMeetupAction: () => ({}) }));
vi.mock("./use-management", () => ({
  useManagement: () => ({
    data: {
      meetup: { slots: management.slots },
      applicants: [
        {
          applicationId: 3,
          nickname: "민수",
          appliedSkillLevel: "C",
          currentSkillLevel: "C",
          slot: {
            slotId: 12,
            minSkillLevel: "C",
            maxSkillLevel: "B",
            capacity: 4,
            seatsLeft: 1,
          },
          stats: { joinedAt: "2026-12-01T00:00:00Z" },
        },
      ],
    },
  }),
}));

test("주최자가 지운 구간을 가리키는 신청은 신청에 든 구간을 보여준다", () => {
  // 상세의 구간에는 지운 12번이 없다.
  management.slots = [{ id: 11, label: "D~초심", capacity: 2, seatsLeft: 2 }];
  render(<ApplicantPage meetupId="7" applicationId={3} />);

  expect(screen.getByText("신청한 구간").parentElement).toHaveTextContent(/B~C.*1자리/);
});
