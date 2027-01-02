"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmSheet } from "@/components/AppBottomSheet";
import { AppButton, AppButtonLink } from "@/components/AppButton";
import { AppChip } from "@/components/AppChip";
import { AppRadioGroup } from "@/components/AppRadioGroup";
import { AppTag } from "@/components/AppTag";
import { useToast } from "@/components/AppToast";
import { GradeBadge } from "@/components/GradeBadge";
import { ErrorText, LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { MemberGate } from "@/features/auth/MemberGate";
import { gradeOf, type SkillLevel } from "@/features/profile/profile";
import { errorMessage, request } from "@/lib/api-client";
import { canGoBack, openPath } from "@/lib/navigation";
import { GradeLine } from "./GradeLine";
import styles from "./manage.module.css";
import meetupStyles from "./meetup.module.css";
import {
  cancelMessage,
  hasStarted,
  type Participant,
  REMOVAL_REASONS,
  type RemovalReason,
} from "./participation";
import { useManagement } from "./use-management";
import { useMeetupAction } from "./use-meetup-action";

const TITLE = "모임 관리";

/** 모임 관리(A11). 주최자가 신청과 참가자를 보고, 마감하거나 취소한다. */
export function ManagePage({ id }: { id: string }) {
  return (
    <MemberGate title={TITLE} from={`/m/${id}/manage`}>
      {() => <Management id={id} />}
    </MemberGate>
  );
}

function Management({ id }: { id: string }) {
  const router = useRouter();
  const showToast = useToast();
  const { data, error: loadError, reload, retry } = useManagement(id);
  const { act, acting, error, notice } = useMeetupAction<"close" | "cancel" | `remove ${number}`>(
    reload,
  );
  const [confirming, setConfirming] = useState<"close" | "cancel" | null>(null);
  /** 내보내려는 사람. 처음에는 고른 이유가 없다. */
  const [removing, setRemoving] = useState<{ who: Participant; reason: RemovalReason | null }>();
  /** 마지막으로 누른 것이 내보내기면 오류를 참가자 아래에 보여준다. */
  const [errorInList, setErrorInList] = useState(false);
  const back = () => (canGoBack() ? router.back() : router.push("/my-meetups"));

  if (!data) {
    return (
      <PageLayout title={TITLE} onBack={back}>
        {loadError ? <LoadError message={errorMessage(loadError)} onRetry={retry} /> : <Loading />}
      </PageLayout>
    );
  }

  const { meetup, applicants } = data;
  const joined = data.participants.filter(({ status }) => status === "JOINED");
  const left = data.participants.filter(({ status }) => status === "CANCELED");
  const removed = data.participants.filter(({ status }) => status === "REMOVED_BY_HOST");
  const canceled = meetup.status === "CANCELED";
  const editable = !canceled && !hasStarted(meetup.startAt);

  const remove = async () => {
    if (!removing?.reason) return;
    const { who, reason } = removing;
    setRemoving(undefined);
    setErrorInList(true);
    const result = await act(
      `remove ${who.participantId}`,
      () => request("POST", `/api/participants/${who.participantId}/remove`, { reason }),
      {
        failTitle: "내보내지 못했어요",
        doneCodes: ["PARTICIPANT_NOT_JOINED"],
        // 상대가 먼저 취소했을 때도 같은 오류가 온다.
        confirmDone: async () => {
          const all = await request<Participant[]>(
            "GET",
            `/api/meetups/${id}/participants?includeCanceled=true`,
          );
          return all.some(
            ({ participantId, status }) =>
              participantId === who.participantId && status === "REMOVED_BY_HOST",
          );
        },
      },
    );
    if (result === "done") showToast(`${who.nickname} 님을 내보냈어요`);
  };
  const close = async () => {
    setConfirming(null);
    setErrorInList(false);
    const result = await act("close", () => request("POST", `/api/meetups/${id}/close`), {
      failTitle: "마감하지 못했어요",
      doneCodes: ["MEETUP_NOT_OPEN"],
    });
    if (result === "done") showToast("모집을 마감했어요");
  };
  const cancel = async () => {
    setConfirming(null);
    setErrorInList(false);
    const result = await act("cancel", () => request("POST", `/api/meetups/${id}/cancel`), {
      failTitle: "취소하지 못했어요",
      doneCodes: ["MEETUP_ALREADY_CANCELED"],
    });
    if (result === "done") showToast("모임을 취소했어요");
  };

  return (
    <PageLayout title={TITLE} onBack={back}>
      <div className={meetupStyles.stack}>
        <div className={meetupStyles.group}>
          {canceled && <h2 className={meetupStyles.display}>취소된 모임이에요</h2>}
          {canceled ? (
            <p className={meetupStyles.cardTitle}>{meetup.period}</p>
          ) : (
            <h2 className={meetupStyles.display}>{meetup.period}</h2>
          )}
          <p>{meetup.location}</p>
          {!canceled && (
            <>
              <GradeLine composition={meetup.composition} slots={meetup.slots} />
              <p>
                {meetup.slots
                  .map(
                    ({ label, capacity, seatsLeft }) =>
                      `${label} ${capacity - seatsLeft}/${capacity}명`,
                  )
                  .join(" · ")}
              </p>
            </>
          )}
          <AppButton kind="secondary" onClick={() => openPath(router, `/m/${id}`)}>
            모집 글 보기
          </AppButton>
          {editable && (
            <AppButtonLink kind="secondary" href={`/m/${id}/edit`}>
              모집 글 수정
            </AppButtonLink>
          )}
        </div>
        {!canceled && (
          <>
            <section className={meetupStyles.group}>
              <h3 className={meetupStyles.section}>확인할 신청 {applicants.length}건</h3>
              {applicants.length === 0 && (
                <p className={styles.empty}>아직 확인할 신청이 없어요</p>
              )}
              <ul>
                {applicants.map(({ applicationId, appliedSkillLevel, nickname, stats }) => (
                  <li key={applicationId}>
                    <Link href={`/m/${id}/manage/${applicationId}`} className={styles.person}>
                      <Person level={appliedSkillLevel} name={nickname}>
                        {stats.firstTime ? (
                          <AppTag>첫 참여</AppTag>
                        ) : (
                          `참여 ${stats.participationCount}회 · 노쇼 ${stats.noShowCount}회`
                        )}
                      </Person>
                      <svg viewBox="0 0 24 24" aria-hidden>
                        <path d="M9 5l7 7-7 7" />
                      </svg>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
            <section className={meetupStyles.group}>
              <h3 className={meetupStyles.section}>참가자 {joined.length}명</h3>
              {joined.length === 0 && <p className={styles.empty}>아직 참가자가 없어요</p>}
              <ul>
                {joined.map((who) => (
                  <li key={who.participantId} className={styles.person}>
                    <Person level={who.skillLevel} name={who.nickname} />
                    {editable && (
                      <AppChip
                        label={`${who.nickname} 내보내기`}
                        onClick={() => {
                          if (!acting) setRemoving({ who, reason: null });
                        }}
                      >
                        {acting === `remove ${who.participantId}` ? "내보내는 중" : "내보내기"}
                      </AppChip>
                    )}
                  </li>
                ))}
              </ul>
              {errorInList && error && <ErrorText>{error}</ErrorText>}
            </section>
            {left.length > 0 && (
              <section className={meetupStyles.group}>
                <h3 className={meetupStyles.section}>취소한 사람 {left.length}명</h3>
                <ul>
                  {left.map(({ participantId, skillLevel, nickname, lateCancellation }) => (
                    <li key={participantId} className={styles.person}>
                      <Person level={skillLevel} name={nickname}>
                        {lateCancellation && "늦은 취소"}
                      </Person>
                    </li>
                  ))}
                </ul>
              </section>
            )}
            {removed.length > 0 && (
              <section className={meetupStyles.group}>
                <h3 className={meetupStyles.section}>내보낸 사람 {removed.length}명</h3>
                <ul>
                  {removed.map(({ participantId, skillLevel, nickname, removalReason }) => (
                    <li key={participantId} className={styles.person}>
                      <Person level={skillLevel} name={nickname}>
                        {REMOVAL_REASONS[removalReason as RemovalReason]}
                      </Person>
                    </li>
                  ))}
                </ul>
              </section>
            )}
            {editable && (
              <div className={meetupStyles.group}>
                {!errorInList && error && <ErrorText>{error}</ErrorText>}
                {meetup.status === "OPEN" && (
                  <AppButton
                    kind="secondary"
                    loading={acting === "close"}
                    onClick={() => setConfirming("close")}
                  >
                    모집 마감하기
                  </AppButton>
                )}
                <AppButton
                  kind="danger"
                  loading={acting === "cancel"}
                  onClick={() => setConfirming("cancel")}
                >
                  모임 취소하기
                </AppButton>
              </div>
            )}
          </>
        )}
      </div>
      <ConfirmSheet
        open={confirming === "close"}
        onClose={() => setConfirming(null)}
        title="모집을 마감할까요?"
        confirmLabel="마감하기"
        onConfirm={close}
      >
        <p>
          새 신청을 더 받지 않고, 다시 모집할 수 없어요. 이미 받은 신청은 모임이 시작되기 전까지
          승인할 수 있어요
        </p>
      </ConfirmSheet>
      <ConfirmSheet
        open={confirming === "cancel"}
        onClose={() => setConfirming(null)}
        title="모임을 취소할까요?"
        confirmLabel="모임 취소하기"
        onConfirm={cancel}
      >
        <p>{cancelMessage(applicants.length, joined.length)}</p>
      </ConfirmSheet>
      <ConfirmSheet
        open={removing !== undefined}
        onClose={() => setRemoving(undefined)}
        title={`${removing?.who.nickname} 님을 내보낼까요?`}
        confirmLabel={removing?.reason ? "내보내기" : "이유를 골라 주세요"}
        blocked={!removing?.reason}
        onConfirm={remove}
      >
        <AppRadioGroup
          label="내보내는 이유"
          options={REMOVAL_REASONS}
          selected={removing?.reason ?? null}
          onSelect={(reason) => setRemoving((before) => before && { ...before, reason })}
        />
        <p>
          되돌릴 수 없고, 상대는 이 모임에 다시 신청할 수 없어요. 고른 이유는 상대에게 보여요.{" "}
          {meetup.status === "OPEN"
            ? "자리는 다시 열려요"
            : "모집이 마감돼 새 신청은 받을 수 없어요"}
        </p>
      </ConfirmSheet>
      {notice}
    </PageLayout>
  );
}

function Person({
  level,
  name,
  children,
}: {
  level: SkillLevel;
  name: string;
  children?: React.ReactNode;
}) {
  return (
    <>
      <GradeBadge grade={gradeOf(level)} />{" "}
      <span className={styles.name}>
        <strong>{name}</strong> {children && <span className={styles.about}>{children}</span>}
      </span>
    </>
  );
}
