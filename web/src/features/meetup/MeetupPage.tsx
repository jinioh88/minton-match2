"use client";

import { useRouter } from "next/navigation";
import { AppButton, AppButtonLink } from "@/components/AppButton";
import { ErrorText, PageLayout } from "@/components/PageLayout";
import { useSession, viewerOf } from "@/features/auth/session";
import { levelLabel } from "@/features/profile/profile";
import { errorMessage } from "@/lib/api-client";
import { canGoBack } from "@/lib/navigation";
import { useResource } from "@/lib/use-resource";
import { GradeLine } from "./GradeLine";
import { dropMeetupList } from "./list";
import {
  blockedReason,
  type MeetupResponse,
  type MemberMeetup,
  type PublicMeetup,
  slotNote,
  toMemberMeetup,
} from "./meetup";
import styles from "./meetup.module.css";
import { SlotRow } from "./SlotRow";

/** 신청할 수 없는 글은 맨 위에 상태를 먼저 보여준다. */
const ENDED_TITLES = { CLOSED: "모집이 끝났어요", CANCELED: "취소된 모임이에요" };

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
  const memberMeetup = mine.data && toMemberMeetup(mine.data);
  const shown = memberMeetup ?? meetup;
  const error =
    session.status === "error" ? session.message : mine.error ? errorMessage(mine.error) : null;

  const footer = () => {
    if (error) {
      return (
        <AppButton kind="secondary" onClick={isMember ? mine.retry : reloadSession}>
          다시 불러오기
        </AppButton>
      );
    }
    // 신청할 수 있는지 알기 전에는 어느 쪽으로도 보이지 않게 한다.
    if (session.status === "loading" || (isMember && !memberMeetup)) {
      return <AppButton loading>신청하기</AppButton>;
    }
    if (shown.status === "CANCELED") return <OtherMeetups />;
    const reason =
      isMember && memberMeetup
        ? blockedReason(memberMeetup, session.profile.skillLevel)
        : shown.status === "OPEN"
          ? null
          : "모집이 끝났어요";
    // 신청(S07)이 생기면 신청할 수 있을 때의 동작을 넣는다.
    return <AppButton blocked>{reason ?? "신청은 준비 중이에요"}</AppButton>;
  };

  return (
    <PageLayout
      title="모집 글"
      onBack={() => (canGoBack() ? router.back() : router.push("/"))}
      footer={footer()}
    >
      {error && <ErrorText>{`내 정보를 확인하지 못했어요. ${error}`}</ErrorText>}
      <MeetupContent meetup={shown} member={memberMeetup} />
    </PageLayout>
  );
}

/** 찾기를 새로 읽어 다른 글을 보게 한다. */
export function OtherMeetups() {
  return (
    <AppButtonLink href="/" onClick={dropMeetupList}>
      다른 모임 보기
    </AppButtonLink>
  );
}

function MeetupContent({ meetup, member }: { meetup: PublicMeetup; member?: MemberMeetup }) {
  const { status, period, location, conditions, composition, slots, description } = meetup;
  const endedTitle = status === "OPEN" ? null : ENDED_TITLES[status];
  const people = composition.reduce((total, { count }) => total + count, 0);

  return (
    <div className={styles.stack}>
      <div className={styles.group}>
        {endedTitle && <h2 className={styles.display}>{endedTitle}</h2>}
        {endedTitle ? (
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
