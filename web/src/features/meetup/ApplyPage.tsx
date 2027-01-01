"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { AppButton, AppButtonLink } from "@/components/AppButton";
import { AppTextField } from "@/components/AppTextField";
import { useToast } from "@/components/AppToast";
import { GradeBadge } from "@/components/GradeBadge";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { MemberGate } from "@/features/auth/MemberGate";
import { useSession, viewerOf } from "@/features/auth/session";
import { gradeOf, type Profile } from "@/features/profile/profile";
import { errorMessage, request } from "@/lib/api-client";
import { clearDraft, loadDraft, saveDraft } from "@/lib/drafts";
import { returnTo } from "@/lib/navigation";
import { useResource } from "@/lib/use-resource";
import { canApply, type MeetupResponse, toMemberMeetup } from "./meetup";
import styles from "./meetup.module.css";
import { MAX_MESSAGE, startsSoon } from "./participation";
import { useMeetupAction } from "./use-meetup-action";

const draftName = (id: string) => `apply:${id}`;

/** 신청하기(A07). */
export function ApplyPage({ id }: { id: string }) {
  const path = `/m/${id}/apply`;
  return (
    <MemberGate title="신청하기" from={path}>
      {/* 다른 회원으로 바뀌면 앞사람이 적던 내용을 버린다. */}
      {(profile) => (
        <ApplyForm key={profile.memberId} id={id} me={profile} />
      )}
    </MemberGate>
  );
}

function ApplyForm({ id, me }: { id: string; me: Profile }) {
  const router = useRouter();
  const showToast = useToast();
  const { session } = useSession();
  const detail = `/m/${id}`;
  const { data, error: loadError, retry } = useResource<MeetupResponse>(
    viewerOf(session),
    `/api/meetups/${id}`,
  );
  const [message, setMessage] = useState(
    () => loadDraft<string>(draftName(id), me.memberId) ?? "",
  );
  const { act, acting, error, notice } = useMeetupAction<"apply">();
  const finished = useRef(false);

  const meetup = data && toMemberMeetup(data);
  const applicable = meetup !== undefined && canApply(meetup);

  useEffect(() => {
    // 신청할 수 없으면 상세에서 이유를 보여준다. 보내는 중에는 그 결과를 먼저 알린다.
    if (meetup && !applicable && !acting && !finished.current) void returnTo(router, detail);
  }, [meetup, applicable, acting, router, detail]);

  /** 이 화면과 로그인 화면, 잠깐 보고 올 `peek`에 있는 동안만 남긴다. */
  const save = (value: string, ...peek: string[]) => {
    if (value === "") clearDraft(draftName(id));
    else saveDraft(draftName(id), me.memberId, value, [`${detail}/apply`, ...peek]);
  };

  const change = (value: string) => {
    setMessage(value);
    save(value);
  };

  const send = async () => {
    const result = await act(
      "apply",
      () =>
        request("POST", `/api/meetups/${id}/applications`, { message: message.trim() || null }),
      {
        failTitle: "신청하지 못했어요",
        doneCodes: ["ALREADY_APPLIED", "ALREADY_PARTICIPATING"],
      },
    );
    if (result === "failed") return;
    finished.current = true;
    clearDraft(draftName(id));
    if (result === "done") showToast("신청을 보냈어요");
    await returnTo(router, detail);
  };

  const back = () => {
    if (!acting) void returnTo(router, detail);
  };

  if (!meetup || (!applicable && !acting)) {
    return (
      <PageLayout title="신청하기" onBack={back}>
        {loadError ? <LoadError message={errorMessage(loadError)} onRetry={retry} /> : <Loading />}
      </PageLayout>
    );
  }

  const slot = meetup.slots.find(({ myLevelInRange }) => myLevelInRange);
  return (
    <PageLayout
      title="신청하기"
      onBack={back}
      error={error}
      footer={
        <AppButton loading={acting !== null} onClick={send}>
          신청 보내기
        </AppButton>
      }
    >
      <div className={styles.stack}>
        <div className={styles.group}>
          <h2 className={styles.display}>{meetup.period}</h2>
          <p>{meetup.location}</p>
          {slot && (
            <p className={`${styles.slot} ${styles.mySlot}`}>
              <span>
                <strong className={styles.section}>{slot.label}</strong> 자리에 신청해요
              </span>
              <GradeBadge grade={gradeOf(me.skillLevel)} />
            </p>
          )}
        </div>
        <div className={styles.group}>
          <AppTextField
            label="주최자에게 한마디 (선택)"
            placeholder="예: 시작한 지 3개월 됐어요. 잘 부탁드려요!"
            rows={4}
            maxLength={MAX_MESSAGE}
            value={message}
            disabled={acting !== null}
            onChange={change}
          />
          <p className={styles.note}>승인 전에는 자유롭게 취소할 수 있어요</p>
          {startsSoon(meetup.startAt) && (
            <p className={styles.note}>승인된 뒤 취소하면 늦은 취소로 기록돼요</p>
          )}
        </div>
        {meetup.conflict && (
          <section className={styles.group}>
            <h3 className={styles.section}>{meetup.conflict.message}</h3>
            {meetup.conflict.meetupId !== null && (
              <AppButtonLink
                href={`/m/${meetup.conflict.meetupId}`}
                kind="secondary"
                onClick={() => save(message, `/m/${meetup.conflict?.meetupId}`)}
              >
                그 모임 보기
              </AppButtonLink>
            )}
          </section>
        )}
      </div>
      {notice}
    </PageLayout>
  );
}
