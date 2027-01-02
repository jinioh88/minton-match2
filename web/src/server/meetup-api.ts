import "server-only";
import type { NextRequest } from "next/server";
import { callAsMember, isId, mutation, notFound, pickQuery, relay } from "./handler";

type MeetupContext = { params: Promise<{ meetupId: string }> };
type ApplicationContext = { params: Promise<{ applicationId: string }> };
type ParticipantContext = { params: Promise<{ participantId: string }> };

const noMeetup = () => notFound("MEETUP_NOT_FOUND", "모임을 찾을 수 없어요");

/** 회원만 읽는 `/meetups/{번호}` 아래의 주소. */
export const readOfMeetup =
  (path: string, query: string[] = []) =>
  async (request: NextRequest, { params }: MeetupContext) => {
    const { meetupId } = await params;
    if (!isId(meetupId)) return noMeetup();
    return relay(
      await callAsMember(
        request,
        "GET",
        `/api/v1/meetups/${meetupId}${path}${pickQuery(request, query)}`,
      ),
    );
  };

/** `/meetups/{번호}` 아래의 주소로 값을 바꾼다. `toBody`가 없으면 본문을 보내지 않는다. */
export const changeOfMeetup = (
  method: "POST" | "PATCH" | "DELETE",
  path: string,
  toBody?: (body: Record<string, unknown>) => unknown,
) =>
  mutation<MeetupContext>(async (request, body, { params }) => {
    const { meetupId } = await params;
    if (!isId(meetupId)) return noMeetup();
    return relay(
      await callAsMember(request, method, `/api/v1/meetups/${meetupId}${path}`, toBody?.(body)),
    );
  });

export const decideApplication = (decision: "approve" | "reject") =>
  mutation<ApplicationContext>(async (request, _body, { params }) => {
    const { applicationId } = await params;
    if (!isId(applicationId)) {
      return notFound("APPLICATION_NOT_FOUND", "신청을 찾을 수 없어요");
    }
    return relay(
      await callAsMember(request, "POST", `/api/v1/applications/${applicationId}/${decision}`),
    );
  });

/** 참가자를 내보낸다. 이유는 주소가 아니라 본문으로 보낸다. */
export const removeParticipant = mutation<ParticipantContext>(
  async (request, { reason }, { params }) => {
    const { participantId } = await params;
    if (!isId(participantId)) return notFound("PARTICIPANT_NOT_FOUND", "참가자를 찾을 수 없어요");
    return relay(
      await callAsMember(request, "POST", `/api/v1/participants/${participantId}/remove`, {
        reason,
      }),
    );
  },
);
