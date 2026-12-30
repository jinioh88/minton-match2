"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { AppButton } from "@/components/AppButton";
import { useToast } from "@/components/AppToast";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { useSession } from "@/features/auth/session";
import { ApiError, errorMessage, refreshTokens, request } from "@/lib/api-client";
import { addLayer, clearLayers } from "@/lib/history-layers";
import { withFrom } from "@/lib/safe-path";
import { AreaPicker, GenderPicker, LevelPicker, NicknameField } from "./fields";
import type { Gender, Member, SkillLevel } from "./profile";
import styles from "./profile.module.css";
import { useNickname } from "./use-nickname";

const STEPS = 3;

/** 프로필 입력(A05). 닉네임과 성별, 급수, 동네의 세 단계다. */
export function ProfileSetupPage({ from }: { from: string }) {
  const router = useRouter();
  const { session, reload } = useSession();
  const { status } = session;

  useEffect(() => {
    if (status !== "member" && status !== "guest") return;
    void clearLayers().then(() =>
      router.replace(status === "member" ? from : withFrom("/login", from)),
    );
  }, [status, from, router]);

  if (status === "profileRequired") return <SetupForm from={from} />;
  return (
    <PageLayout title="프로필 만들기">
      {session.status === "error" ? (
        <LoadError message={session.message} onRetry={reload} />
      ) : (
        <Loading />
      )}
    </PageLayout>
  );
}

function SetupForm({ from }: { from: string }) {
  const router = useRouter();
  const showToast = useToast();
  const { reload, setProfile } = useSession();
  const nickname = useNickname();
  const [step, setStep] = useState(0);
  const [gender, setGender] = useState<Gender | null>(null);
  const [level, setLevel] = useState<SkillLevel | null>(null);
  const [areas, setAreas] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // 브라우저에서 뒤로 가면 화면을 떠나지 않고 앞 단계로 간다.
  useEffect(() => {
    if (step === 0) return;
    const goBack = () => {
      setError(null);
      setStep(step - 1);
    };
    const layers = Array.from({ length: step }, () => addLayer(goBack));
    return () => layers.forEach((remove) => remove());
  }, [step]);

  useEffect(() => {
    window.scrollTo(0, 0);
  }, [step]);

  const goTo = (next: number, message: string | null = null) => {
    setStep(next);
    setError(message);
  };

  const back = async () => {
    if (loading) return;
    if (step > 0) {
      goTo(step - 1);
      return;
    }
    await clearLayers();
    router.push(from);
  };

  /** 잘못된 항목이 있는 단계로 돌아가 이유를 보여준다. 입력한 값은 그대로 둔다. */
  const showError = (error: unknown) => {
    if (error instanceof ApiError) {
      const { fields } = error;
      const rejected = error.code === "NICKNAME_DUPLICATED" ? error.message : fields.nickname;
      if (rejected) {
        nickname.reject(rejected);
        return goTo(0);
      }
      if (fields.gender) return goTo(0, fields.gender);
      if (fields.skillLevel) return goTo(1, fields.skillLevel);
    }
    setError(errorMessage(error));
  };

  const submit = async () => {
    try {
      const profile = await request<Member>("POST", "/api/members/me/profile", {
        nickname: nickname.value,
        gender,
        skillLevel: level,
        areaCodes: areas,
      });
      showToast("가입을 마쳤어요");
      setProfile(profile);
    } catch (error) {
      if (!(error instanceof ApiError && error.code === "PROFILE_ALREADY_COMPLETED")) {
        return showError(error);
      }
      // 지난번 응답을 받지 못했거나 다른 기기에서 마쳤다. 회원 상태가 담긴 토큰을 새로 받는다.
      try {
        await refreshTokens();
        await reload();
      } catch (error) {
        setError(errorMessage(error));
      }
    }
  };

  const next = async () => {
    setError(null);
    setLoading(true);
    if (step === 0) {
      const valid = await nickname.validate();
      if (!gender) setError("성별을 골라 주세요");
      else if (valid) goTo(1);
    } else if (step === 1) {
      if (level) goTo(2);
      else setError("급수를 골라 주세요");
    } else if (areas.length === 0) {
      setError("동네를 한 곳 이상 골라 주세요");
    } else {
      await submit();
    }
    setLoading(false);
  };

  return (
    <PageLayout
      title="프로필 만들기"
      onBack={back}
      error={error}
      footer={
        <AppButton loading={loading} onClick={next}>
          {step < STEPS - 1 ? "다음" : "가입 마치기"}
        </AppButton>
      }
    >
      <div
        role="progressbar"
        aria-label="프로필 입력"
        aria-valuemin={1}
        aria-valuemax={STEPS}
        aria-valuenow={step + 1}
        aria-valuetext={`${STEPS}단계 중 ${step + 1}단계`}
        className={styles.progress}
      >
        <span style={{ width: `${((step + 1) / STEPS) * 100}%` }} />
      </div>
      <div className={styles.fields}>
        {step === 0 && (
          <>
            <h2 className={styles.display}>어떻게 불러 드릴까요?</h2>
            <NicknameField nickname={nickname} />
            <GenderPicker
              selected={gender}
              onSelect={(gender) => {
                setGender(gender);
                setError(null);
              }}
            />
          </>
        )}
        {step === 1 && (
          <>
            <h2 className={styles.display}>급수를 골라 주세요</h2>
            <LevelPicker
              selected={level}
              onSelect={(level) => {
                setLevel(level);
                setError(null);
              }}
            />
          </>
        )}
        {step === 2 && (
          <>
            <h2 className={styles.display}>주로 어디서 치나요?</h2>
            <AreaPicker
              selected={areas}
              onChange={(areas) => {
                setAreas(areas);
                setError(null);
              }}
            />
          </>
        )}
      </div>
    </PageLayout>
  );
}
