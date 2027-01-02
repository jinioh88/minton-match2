"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmSheet } from "@/components/AppBottomSheet";
import { AppButton, AppButtonLink } from "@/components/AppButton";
import { useToast } from "@/components/AppToast";
import { ErrorText, PageLayout } from "@/components/PageLayout";
import { useSession, viewerOf } from "@/features/auth/session";
import { similarPath } from "@/features/find/filter";
import { levelLabel, type Profile } from "@/features/profile/profile";
import { errorMessage, request } from "@/lib/api-client";
import { canGoBack, openPath } from "@/lib/navigation";
import { withFrom } from "@/lib/safe-path";
import { useResource } from "@/lib/use-resource";
import { GradeLine } from "./GradeLine";
import { dropMeetupLists } from "./list";
import {
  blockedReason,
  type Change,
  type MeetupResponse,
  type MemberMeetup,
  type PublicMeetup,
  slotNote,
  toMemberMeetup,
} from "./meetup";
import styles from "./meetup.module.css";
import {
  isLate,
  leaveMessage,
  removedMessage,
  standingText,
  withdrawMessage,
} from "./participation";
import { SlotRow } from "./SlotRow";
import { useMeetupAction } from "./use-meetup-action";

const ENDED = "모집이 끝났어요";
const CANCELED = "취소된 모임이에요";

/**
 * 모집 글 상세(A02)이자 공유 페이지(W01).
 * 내려받는 내용은 누구에게나 같은 `meetup`이고, 회원에게 보이는 것은 화면이 열린 뒤에 따로 읽는다.
 */
export function MeetupPage({ id, meetup }: { id: string; meetup: PublicMeetup }) {
  const router = useRouter();
  const { session, reload: reloadSession } = useSession();
  const isMember = session.status === "member";
  const mine = useResource<MeetupResponse>(
    isMember ? viewerOf(session) : null,
    `/api/meetups/${id}`,
  );
  const member = mine.data && toMemberMeetup(mine.data);
  const loadError =
    session.status === "error" ? session.message : mine.error ? errorMessage(mine.error) : null;
  const page = {
    title: "모집 글",
    onBack: () => (canGoBack() ? router.back() : router.push("/")),
  };

  if (isMember && member) {
    return (
      <MemberView id={id} meetup={member} me={session.profile} reload={mine.reload} page={page} />
    );
  }

  const footer = () => {
    if (loadError) {
      return (
        <AppButton kind="secondary" onClick={isMember ? mine.retry : reloadSession}>
          다시 불러오기
        </AppButton>
      );
    }
    // 신청할 수 있는지 알기 전에는 어느 쪽으로도 보이지 않게 한다.
    if (session.status === "loading" || isMember) return <AppButton loading>신청하기</AppButton>;
    if (meetup.status === "CANCELED") return <OtherMeetups />;
    if (meetup.status !== "OPEN") return <AppButton blocked>{ENDED}</AppButton>;
    // 가입을 마치면 보던 글로 돌아와 신청할 수 있는지부터 확인한다.
    const signup = session.status === "profileRequired" ? "/signup/profile" : "/login";
    return <AppButtonLink href={withFrom(signup, `/m/${id}`)}>신청하기</AppButtonLink>;
  };

  return (
    <PageLayout {...page} footer={footer()}>
      {loadError && <ErrorText>{`내 정보를 확인하지 못했어요. ${loadError}`}</ErrorText>}
      <MeetupContent meetup={meetup} />
    </PageLayout>
  );
}

/** 회원에게는 내 상태와 그에 맞는 버튼을 보여준다. */
function MemberView({
  id,
  meetup,
  me,
  reload,
  page,
}: {
  id: string;
  meetup: MemberMeetup;
  me: Profile;
  reload: () => Promise<void>;
  page: { title: string; onBack: () => void };
}) {
  const router = useRouter();
  const showToast = useToast();
  const { act, acting, error, notice } = useMeetupAction<"withdraw" | "leave">(reload);
  /** 확인하는 창. 참가 취소는 창을 연 때를 기준으로 늦은 취소인지 알린다. */
  const [confirming, setConfirming] = useState<{ kind: "withdraw" | "leave"; late: boolean }>();
  const open = meetup.status === "OPEN";
  const late = () =>
    !meetup.lateExempt && meetup.lateFrom !== null && isLate(meetup.lateFrom);
  const close = () => setConfirming(undefined);

  const withdraw = async () => {
    close();
    const result = await act(
      "withdraw",
      () => request("DELETE", `/api/meetups/${id}/applications/me`),
      { failTitle: "취소하지 못했어요", doneCodes: ["APPLICATION_NOT_FOUND"] },
    );
    if (result === "done") showToast("신청을 취소했어요");
  };
  const leave = async () => {
    close();
    // 답을 놓친 뒤 다시 보냈을 때는 응답이 없으므로 보낸 시각으로 판단한다.
    let wasLate = late();
    const result = await act(
      "leave",
      async () => {
        const body = await request<{ lateCancellation: boolean }>(
          "DELETE",
          `/api/meetups/${id}/participants/me`,
        );
        wasLate = body.lateCancellation;
      },
      { failTitle: "취소하지 못했어요", doneCodes: ["PARTICIPATION_NOT_FOUND"] },
    );
    if (result === "done") {
      showToast(`참가를 취소했어요${wasLate ? ". 늦은 취소로 기록됐어요" : ""}`);
    }
  };

  const footer = () => {
    if (meetup.hosting) {
      return <AppButton onClick={() => openPath(router, `/m/${id}/manage`)}>모임 관리</AppButton>;
    }
    if (meetup.status === "CANCELED") return <OtherMeetups />;
    switch (meetup.standing) {
      case "pending":
      case "joined": {
        const kind = meetup.standing === "pending" ? "withdraw" : "leave";
        return (
          <AppButton
            kind="danger"
            loading={acting !== null}
            onClick={() => setConfirming({ kind, late: late() })}
          >
            {kind === "withdraw" ? "신청 취소" : "참가 취소"}
          </AppButton>
        );
      }
      case "rejected":
      case "removed":
        return (
          <AppButtonLink
            href={similarPath(meetup.startAt, meetup.areaCode)}
            onClick={dropMeetupLists}
          >
            비슷한 모임 보기
          </AppButtonLink>
        );
      case "expired":
      case "applicationCanceledByHost":
      case "participationCanceledByHost":
        return <OtherMeetups />;
      case "playing":
      case "played":
      case "unknown":
        return undefined;
      default: {
        const reason = blockedReason(meetup, me.skillLevel);
        return reason === null ? (
          <AppButtonLink href={`/m/${id}/apply`}>신청하기</AppButtonLink>
        ) : (
          <AppButton blocked>{reason}</AppButton>
        );
      }
    }
  };

  return (
    <PageLayout {...page} error={error} footer={footer()}>
      <MeetupContent meetup={meetup} member={meetup} />
      <ConfirmSheet
        open={confirming?.kind === "withdraw"}
        onClose={close}
        title="신청을 취소할까요?"
        confirmLabel="신청 취소하기"
        onConfirm={withdraw}
      >
        <p>{withdrawMessage(open)}</p>
      </ConfirmSheet>
      <ConfirmSheet
        open={confirming?.kind === "leave"}
        onClose={close}
        title="참가를 취소할까요?"
        confirmLabel="참가 취소하기"
        onConfirm={leave}
      >
        <p>{leaveMessage(open, confirming?.late === true, meetup.lateExempt)}</p>
      </ConfirmSheet>
      {notice}
    </PageLayout>
  );
}

/** 찾기를 새로 읽어 다른 글을 보게 한다. */
export function OtherMeetups() {
  return (
    <AppButtonLink href="/" onClick={dropMeetupLists}>
      다른 모임 보기
    </AppButtonLink>
  );
}

/** 맨 위에 먼저 보여줄 말. 취소된 글에서는 거절된 신청 같은 지난 일보다 취소됐다는 것이 먼저다. */
function headingOf(
  { status }: PublicMeetup,
  member?: MemberMeetup,
): { title?: string; message?: string } {
  const standing = member?.standing;
  const text = standing && standingText(standing);
  const byHost =
    standing === "applicationCanceledByHost" || standing === "participationCanceledByHost";
  if (status === "CANCELED" && !byHost) return { title: CANCELED };
  if (standing === "removed") {
    return { ...text, message: removedMessage(member?.removalReason ?? null) };
  }
  if (text?.title) return text;
  return status === "CLOSED" ? { title: ENDED } : {};
}

function MeetupContent({ meetup, member }: { meetup: PublicMeetup; member?: MemberMeetup }) {
  const { status, period, location, conditions, composition, slots, description } = meetup;
  const { title, message } = headingOf(meetup, member);
  const people = composition.reduce((total, { count }) => total + count, 0);

  return (
    <div className={styles.stack}>
      <div className={styles.group}>
        {title && <h2 className={styles.display}>{title}</h2>}
        {message && <p className={styles.message}>{message}</p>}
        {member && member.changes.length > 0 && <Changes changes={member.changes} />}
        {title ? (
          <p className={styles.cardTitle}>{period}</p>
        ) : (
          <h2 className={styles.display}>{period}</h2>
        )}
        <p>{location}</p>
        <p className={styles.note}>{conditions}</p>
      </div>
      {status !== "CANCELED" && (
        <>
          <section className={styles.group}>
            <h3 className={styles.section}>지금 모인 사람 {people}명</h3>
            <GradeLine composition={composition} slots={slots} />
            {/* 바로 위의 급수 줄이 같은 내용을 읽어 준다. */}
            <p aria-hidden>
              {composition.map(({ level, count }) => `${levelLabel(level)} ${count}명`).join(" · ")}
            </p>
          </section>
          <section className={styles.group}>
            <h3 className={styles.section}>남은 자리</h3>
            <ul className={styles.slots}>
              {slots.map((slot) => (
                <SlotRow key={slot.label} slot={slot} note={member && slotNote(member, slot)} />
              ))}
            </ul>
          </section>
          <section className={styles.group}>
            <h3 className={styles.section}>
              {member?.hostNickname ? `주최자 ${member.hostNickname}의 한마디` : "주최자의 한마디"}
            </h3>
            <p className={styles.description}>{description || "남긴 말이 없어요"}</p>
          </section>
        </>
      )}
    </div>
  );
}

/** 신청할 때와 지금의 값을 나란히 보여준다. */
function Changes({ changes }: { changes: Change[] }) {
  return (
    <section className={styles.changes}>
      <h3 className={styles.section}>신청한 뒤 바뀌었어요</h3>
      <dl className={styles.changeList}>
        {changes.map(({ label, before, now }) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>
              <span className={styles.changeWhen}>전</span> {before}
            </dd>
            <dd>
              <span className={styles.changeWhen}>지금</span> <strong>{now}</strong>
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
