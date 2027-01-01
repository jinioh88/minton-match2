"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { useToast } from "@/components/AppToast";
import { EmptyState } from "@/components/EmptyState";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { MemberGate } from "@/features/auth/MemberGate";
import { formatPeriod, levelLabel } from "@/features/profile/profile";
import { errorMessage, request } from "@/lib/api-client";
import { returnTo } from "@/lib/navigation";
import { ApplicantSummary } from "./ApplicantSummary";
import styles from "./manage.module.css";
import { type Slot, toSlot } from "./meetup";
import meetupStyles from "./meetup.module.css";
import { type Applicant, longDate } from "./participation";
import { SlotRow } from "./SlotRow";
import { useManagement } from "./use-management";
import { useMeetupAction } from "./use-meetup-action";

const TITLE = "신청자";

type Props = { meetupId: string; applicationId: number };

/** 신청자 정보(A12). 주최자가 승인하거나 거절한다. */
export function ApplicantPage(props: Props) {
  return (
    <MemberGate title={TITLE} from={`/m/${props.meetupId}/manage/${props.applicationId}`}>
      {() => <Decision {...props} />}
    </MemberGate>
  );
}

function Decision({ meetupId, applicationId }: Props) {
  const router = useRouter();
  const showToast = useToast();
  const { data, error: loadError, retry } = useManagement(meetupId);
  const { act, acting, error, notice } = useMeetupAction<"approve" | "reject">();
  const [confirming, setConfirming] = useState(false);
  /** 처리하는 사이 목록을 새로 읽어 이 신청이 빠져도 결과를 알릴 때까지 그대로 보여준다. */
  const [deciding, setDeciding] = useState<Applicant | null>(null);
  const toManage = () => returnTo(router, `/m/${meetupId}/manage`);
  const back = () => {
    if (!acting) void toManage();
  };

  const applicant =
    deciding ?? data?.applicants.find((item) => item.applicationId === applicationId);
  if (!applicant) {
    return (
      <PageLayout
        title={TITLE}
        onBack={back}
        footer={data && <AppButton onClick={toManage}>모임 관리</AppButton>}
      >
        {data ? (
          <EmptyState title="확인할 신청이 아니에요" message="이미 취소됐거나 처리한 신청이에요" />
        ) : loadError ? (
          <LoadError message={errorMessage(loadError)} onRetry={retry} />
        ) : (
          <Loading />
        )}
      </PageLayout>
    );
  }

  /** 신청은 승인된 뒤 참가를 취소해도 `APPROVED`로 남는다. */
  const isApproved = async () => {
    const approved = await request<Applicant[]>(
      "GET",
      `/api/meetups/${meetupId}/applications?status=APPROVED`,
    );
    return approved.some((item) => item.applicationId === applicationId);
  };

  const decide = async (decision: "approve" | "reject", failTitle: string, done: string) => {
    setConfirming(false);
    setDeciding(applicant);
    const result = await act(
      decision,
      () => request("POST", `/api/applications/${applicationId}/${decision}`),
      {
        failTitle,
        ...(decision === "approve" && {
          doneCodes: ["APPLICATION_NOT_PENDING"],
          confirmDone: isApproved,
        }),
      },
    );
    if (result === "failed") return setDeciding(null);
    if (result === "done") showToast(done);
    await toManage();
  };

  // 남은 자리는 상세의 구간이 기준이다. 신청에 든 구간은 급수 범위만 믿는다.
  const applied = toSlot(applicant.slot);
  const slot = data?.meetup.slots.find(({ id }) => id === applied.id) ?? applied;
  const full = slot.seatsLeft === 0;
  return (
    <PageLayout
      title={TITLE}
      onBack={back}
      error={error}
      footer={
        <>
          {full && (
            <p className={styles.full}>
              {slot.label} 자리가 모두 찼어요. 자리가 나면 승인할 수 있어요
            </p>
          )}
          <div className={styles.decision}>
            <AppButton
              kind="danger"
              loading={acting === "reject"}
              onClick={() => setConfirming(true)}
            >
              거절
            </AppButton>
            <AppButton
              blocked={full}
              loading={acting === "approve"}
              onClick={() =>
                decide("approve", "승인하지 못했어요", `${applicant.nickname} 님을 승인했어요`)
              }
            >
              승인
            </AppButton>
          </div>
        </>
      }
    >
      <ApplicantDetail applicant={applicant} slot={slot} />
      <ConfirmSheet
        open={confirming}
        onClose={() => setConfirming(false)}
        title="이 신청을 거절할까요?"
        confirmLabel="거절하기"
        onConfirm={() => decide("reject", "거절하지 못했어요", "신청을 거절했어요")}
      >
        <p>
          되돌릴 수 없고, 상대는 이 모임에 다시 신청할 수 없어요. 상대에게는 &quot;이번에는 함께하지
          못해요&quot;라고 보여요
        </p>
      </ConfirmSheet>
      {notice}
    </PageLayout>
  );
}

function ApplicantDetail({ applicant, slot }: { applicant: Applicant; slot: Slot }) {
  const { appliedSkillLevel: applied, currentSkillLevel: current } = applicant;
  const { skillLevelUpdatedAt, careerMonths, lessonMonths, stats } = applicant;
  const has = (months?: number | null): months is number => typeof months === "number";
  const introduction = applicant.introduction?.trim();
  const sections = [
    { title: "한마디", text: applicant.message?.trim() || "남긴 말이 없어요" },
    ...(has(careerMonths) ? [{ title: "구력", text: formatPeriod(careerMonths) }] : []),
    ...(has(lessonMonths) ? [{ title: "레슨 기간", text: formatPeriod(lessonMonths) }] : []),
    ...(introduction ? [{ title: "소개", text: introduction }] : []),
  ];
  return (
    <div className={meetupStyles.stack}>
      <div className={meetupStyles.group}>
        <ApplicantSummary applicant={applicant} />
        {applied !== current && (
          <p className={meetupStyles.section}>
            신청할 때 {levelLabel(applied)} · 지금 {levelLabel(current)}
          </p>
        )}
        {skillLevelUpdatedAt && (
          <p className={meetupStyles.note}>급수를 {longDate(skillLevelUpdatedAt)}에 바꿨어요</p>
        )}
      </div>
      {sections.map(({ title, text }) => (
        <section key={title} className={meetupStyles.group}>
          <h3 className={meetupStyles.section}>{title}</h3>
          <p className={meetupStyles.description}>{text}</p>
        </section>
      ))}
      {/* `2026년 12월`까지만 보여준다. */}
      <p className={meetupStyles.note}>
        {longDate(stats.joinedAt).split(" ").slice(0, 2).join(" ")}에 가입했어요
      </p>
      <section className={meetupStyles.group}>
        <h3 className={meetupStyles.section}>신청한 구간</h3>
        <ul>
          <SlotRow slot={slot} />
        </ul>
      </section>
    </div>
  );
}
