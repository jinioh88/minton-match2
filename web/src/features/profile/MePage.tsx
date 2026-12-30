"use client";

import { useState } from "react";
import { ConfirmSheet } from "@/components/AppBottomSheet";
import { AppButton, AppButtonLink } from "@/components/AppButton";
import { useToast } from "@/components/AppToast";
import { GradeBadge } from "@/components/GradeBadge";
import { PageLayout } from "@/components/PageLayout";
import { MemberGate } from "@/features/auth/MemberGate";
import { errorMessage, logout } from "@/lib/api-client";
import { areaLabel, formatPeriod, GENDERS, gradeOf, levelLabel, type Profile } from "./profile";
import styles from "./profile.module.css";

const joinedFormat = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "long",
});

/** 내 정보(A19). 설정 화면(A21)이 생길 때까지 로그아웃도 여기 둔다. */
export function MePage() {
  return (
    <MemberGate title="내 정보" from="/me">
      {(profile) => <MyProfile profile={profile} />}
    </MemberGate>
  );
}

function MyProfile({ profile }: { profile: Profile }) {
  const showToast = useToast();
  const [confirming, setConfirming] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const leave = async () => {
    setConfirming(false);
    setLoading(true);
    setError(null);
    try {
      await logout();
      showToast("로그아웃했어요");
    } catch (error) {
      setError(errorMessage(error));
      setLoading(false);
    }
  };

  const { careerMonths, lessonMonths, introduction, skillLevel } = profile;
  const hasEmptyOptional = [careerMonths, lessonMonths, introduction].includes(null);
  const items = [
    ["급수", `${levelLabel(skillLevel)} (자가 신고)`],
    ["성별", GENDERS[profile.gender]],
    ["선호 동네", profile.areas.map(areaLabel).join(", ")],
    ["구력", careerMonths === null ? null : formatPeriod(careerMonths)],
    [
      "레슨 기간",
      lessonMonths === null ? null : lessonMonths === 0 ? "받은 적 없음" : formatPeriod(lessonMonths),
    ],
    ["소개", introduction],
    ["가입", joinedFormat.format(new Date(profile.joinedAt))],
  ].filter((item): item is [string, string] => item[1] !== null);

  return (
    <PageLayout title="내 정보" error={error}>
      <div className={styles.form}>
        <div className={styles.name}>
          <span aria-hidden>
            <GradeBadge grade={gradeOf(skillLevel)} />
          </span>
          <h2 className={styles.display}>{profile.nickname}</h2>
        </div>
        <dl className={styles.items}>
          {items.map(([label, value]) => (
            <div key={label}>
              <dt>{label}</dt>
              <dd className={styles.introduction}>{value}</dd>
            </div>
          ))}
        </dl>
        <div className={styles.actions}>
          <AppButtonLink href="/me/edit">
            {hasEmptyOptional ? "프로필 더 채우기" : "프로필 수정"}
          </AppButtonLink>
          <AppButton kind="secondary" loading={loading} onClick={() => setConfirming(true)}>
            로그아웃
          </AppButton>
        </div>
      </div>
      <ConfirmSheet
        open={confirming}
        onClose={() => setConfirming(false)}
        title="로그아웃할까요?"
        confirmLabel="로그아웃하기"
        onConfirm={leave}
      >
        <p>다른 기기에서도 30분 안에 로그아웃돼요.</p>
        <p>함께 쓰는 기기라면 카카오계정도 로그아웃해 주세요.</p>
      </ConfirmSheet>
    </PageLayout>
  );
}
