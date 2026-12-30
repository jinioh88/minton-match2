"use client";

import { AppButtonLink } from "@/components/AppButton";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import type { Profile } from "@/features/profile/profile";
import { withFrom } from "@/lib/safe-path";
import styles from "./auth.module.css";
import { useSession } from "./session";

type Props = {
  title: string;
  /** 가입을 마치고 돌아올 화면. */
  from: string;
  children: (profile: Profile) => React.ReactNode;
};

/** 회원에게만 보여준다. 아니면 가입이나 프로필 입력으로 안내한다. */
export function MemberGate({ title, from, children }: Props) {
  const { session, reload } = useSession();
  if (session.status === "member") return children(session.profile);

  return (
    <PageLayout title={title}>
      {session.status === "loading" && <Loading />}
      {session.status === "error" && <LoadError message={session.message} onRetry={reload} />}
      {session.status === "guest" && (
        <Guide
          heading="가입하면 쓸 수 있어요"
          message="모집 글은 가입하지 않아도 볼 수 있어요. 신청하거나 모임을 열 때만 가입이 필요해요."
          button="가입하고 시작하기"
          href={withFrom("/login", from)}
        />
      )}
      {session.status === "profileRequired" && (
        <Guide
          heading="프로필을 마저 입력해 주세요"
          message="닉네임, 급수, 동네를 고르면 가입이 끝나요."
          button="이어서 입력하기"
          href={withFrom("/signup/profile", from)}
        />
      )}
    </PageLayout>
  );
}

function Guide(props: { heading: string; message: string; button: string; href: string }) {
  return (
    <div className={styles.stack}>
      <h2 className={styles.display}>{props.heading}</h2>
      <p>{props.message}</p>
      <AppButtonLink href={props.href}>{props.button}</AppButtonLink>
    </div>
  );
}
