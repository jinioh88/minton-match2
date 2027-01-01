import { useSession, viewerOf } from "@/features/auth/session";
import { useResource } from "@/lib/use-resource";
import { type MeetupResponse, toMemberMeetup } from "./meetup";
import type { Applicant, Participant } from "./participation";

/** 모임 관리의 내용. 셋을 모두 읽은 뒤에 보여준다. 주최자가 아니면 api가 거절한다. */
export function useManagement(id: string) {
  const viewer = viewerOf(useSession().session);
  const path = `/api/meetups/${id}`;
  const detail = useResource<MeetupResponse>(viewer, path);
  const applicants = useResource<Applicant[]>(viewer, `${path}/applications`);
  const participants = useResource<Participant[]>(
    viewer,
    `${path}/participants?includeCanceled=true`,
  );
  const all = [detail, applicants, participants];

  return {
    data:
      detail.data && applicants.data && participants.data
        ? {
            meetup: toMemberMeetup(detail.data),
            applicants: applicants.data,
            participants: participants.data,
          }
        : null,
    error: all.find(({ error }) => error !== undefined)?.error,
    reload: async () => {
      await Promise.all(all.map(({ reload }) => reload()));
    },
    retry: () => all.forEach(({ retry }) => retry()),
  };
}
