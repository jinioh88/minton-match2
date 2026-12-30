"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { AppBottomSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { AppCheckbox } from "@/components/AppCheckbox";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { ApiError, errorMessage, request } from "@/lib/api-client";
import { clearLayers } from "@/lib/history-layers";
import { withFrom } from "@/lib/safe-path";
import styles from "./auth.module.css";
import { useSession } from "./session";

type Props = { from: string };

/** 약관 동의(A04). */
export function TermsPage({ from }: Props) {
  const router = useRouter();
  const { session, reload } = useSession();
  const { status } = session;

  useEffect(() => {
    // 가입을 마쳤거나, 이미 가입한 사람이 뒤로 와서 이 화면을 열었다.
    if (status === "member") router.replace(from);
    if (status === "profileRequired") router.replace(withFrom("/signup/profile", from));
  }, [status, from, router]);

  // 스크립트가 준비되기 전에 체크하면 풀리므로, 로그인 상태를 확인한 뒤에 보여준다.
  if (status === "guest") return <TermsForm from={from} />;
  return (
    <PageLayout title="약관 동의">
      {session.status === "error" ? <LoadError message={session.message} onRetry={reload} /> : <Loading />}
    </PageLayout>
  );
}

function TermsForm({ from }: Props) {
  const router = useRouter();
  const { reload } = useSession();
  const [age, setAge] = useState(false);
  const [terms, setTerms] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [expired, setExpired] = useState<string | null>(null);

  const submit = async () => {
    setLoading(true);
    setError(null);
    try {
      await request("POST", "/api/auth/signup", { ageConfirmed: age, termsAgreed: terms });
      await reload();
    } catch (error) {
      if (
        error instanceof ApiError &&
        ["SIGNUP_TOKEN_INVALID", "ALREADY_SIGNED_UP"].includes(error.code)
      ) {
        setExpired(error.message);
      } else {
        setError(errorMessage(error));
      }
    }
    setLoading(false);
  };

  const backToLogin = async () => {
    await clearLayers();
    router.replace(withFrom("/login", from));
  };

  return (
    <PageLayout
      title="약관 동의"
      onBack={backToLogin}
      error={error}
      footer={
        <AppButton
          loading={loading}
          disabledReason={age && terms ? undefined : "모두 확인하면 다음으로 갈 수 있어요"}
          onClick={submit}
        >
          다음
        </AppButton>
      }
    >
      <h2 className={styles.display}>
        시작하기 전에
        <br />
        확인해 주세요
      </h2>
      <div className={styles.terms}>
        <AppCheckbox
          strong
          checked={age && terms}
          onChange={(checked) => {
            setAge(checked);
            setTerms(checked);
          }}
        >
          모두 확인했어요
        </AppCheckbox>
      </div>
      <div className={styles.terms}>
        <div className={styles.term}>
          <AppCheckbox checked={age} onChange={setAge}>
            만 14세 이상이에요
          </AppCheckbox>
        </div>
        <div className={styles.term}>
          <AppCheckbox checked={terms} onChange={setTerms}>
            이용약관에 동의해요
          </AppCheckbox>
          <DocumentLink title="이용약관" label="보기" href="/terms" />
        </div>
      </div>
      <div className={styles.terms}>
        <p className={styles.note}>
          개인정보를 어떻게 다루는지는 개인정보 처리방침에서 볼 수 있어요.
        </p>
        <DocumentLink title="개인정보 처리방침" label="개인정보 처리방침 보기" href="/privacy" />
      </div>

      <AppBottomSheet
        open={expired !== null}
        onClose={backToLogin}
        title="다시 로그인해 주세요"
        footer={<AppButton onClick={backToLogin}>로그인으로 돌아가기</AppButton>}
      >
        <p>{expired}</p>
      </AppBottomSheet>
    </PageLayout>
  );
}

/** 문서를 새 탭에서 연다. 적던 내용이 이 화면에 남아 있게 한다. */
function DocumentLink({ title, label, href }: { title: string; label: string; href: string }) {
  return (
    <a
      className={styles.document}
      href={href}
      target="_blank"
      rel="noopener"
      aria-label={`${title} 보기`}
    >
      {label}
    </a>
  );
}
