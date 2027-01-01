"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { AppButton } from "@/components/AppButton";
import { PageLayout } from "@/components/PageLayout";
import { cameBack, canGoBack } from "@/lib/navigation";
import { withFrom } from "@/lib/safe-path";
import styles from "./auth.module.css";
import { useLastProvider } from "./last-provider";
import { useSession } from "./session";

type Props = { from: string; enabled: boolean; failed: boolean };

/** 로그인(A03). 마치면 `from`으로 돌아간다. */
export function LoginPage({ from, enabled, failed }: Props) {
  const router = useRouter();
  const { status } = useSession().session;
  const lastProvider = useLastProvider();

  useEffect(() => {
    // 로그인을 마친 사람이 뒤로 가서 왔으면 방금 본 화면으로 되돌리지 않는다.
    if (status === "member") router.replace(cameBack() ? "/" : from);
    if (status === "profileRequired") router.replace(withFrom("/signup/profile", from));
  }, [status, from, router]);

  return (
    <PageLayout
      onBack={() => (canGoBack() ? router.back() : router.push(from))}
      error={failed ? "카카오 로그인을 마치지 못했어요. 다시 시도해 주세요" : null}
      footer={
        <>
          {lastProvider === "KAKAO" && (
            <p className={`${styles.note} ${styles.center}`}>마지막에 카카오로 로그인했어요</p>
          )}
          {enabled ? (
            // 웹 서버를 거쳐 카카오로 나가므로 미리 불러오는 Link를 쓰지 않는다.
            <a className={styles.kakao} href={withFrom("/api/auth/kakao", from)}>
              <svg viewBox="0 0 19 20" aria-hidden>
                <path d="M9.5005 3.08081C13.2685 3.08091 16.3418 5.72991 16.3419 9.03952C16.3419 12.3424 13.2685 14.9915 9.5005 14.9916C9.1365 14.9916 8.77883 14.9712 8.42831 14.924L8.37397 14.9134L6.5079 16.3004C5.91032 16.7443 5.06157 16.3205 5.05732 15.5761L5.04605 13.5602L5.03147 13.549C3.36652 12.3491 2.68543 11.2233 2.65846 9.16741V9.03289C2.65846 5.72993 5.73244 3.08081 9.5005 3.08081Z" />
              </svg>
              카카오 로그인
            </a>
          ) : (
            <AppButton disabledReason="로그인은 아직 준비 중이에요">카카오 로그인</AppButton>
          )}
        </>
      }
    >
      <div className={`${styles.stack} ${styles.intro}`}>
        <h1 className={styles.display}>
          3초 만에 가입하고
          <br />
          빈자리에 신청하세요
        </h1>
        <p>모임마다 따로 가입하지 않아도 돼요.</p>
      </div>
    </PageLayout>
  );
}
