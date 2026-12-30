"use client";

import { useRouter } from "next/navigation";
import { useEffect, useId, useState } from "react";
import { AppBottomSheet, ConfirmSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { AppCheckbox } from "@/components/AppCheckbox";
import { AppTextField } from "@/components/AppTextField";
import { useToast } from "@/components/AppToast";
import { GradeBadge } from "@/components/GradeBadge";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { useSession } from "@/features/auth/session";
import { ApiError, errorMessage, request } from "@/lib/api-client";
import { addLayer, clearLayers } from "@/lib/history-layers";
import {
  type AreaGroup,
  AreaPicker,
  GenderPicker,
  LevelPicker,
  NicknameField,
} from "./fields";
import {
  areaLabel,
  changesFrom,
  gradeOf,
  levelLabel,
  MAX_INTRODUCTION,
  type Member,
  OPTIONAL_INFO_VERSION,
  parsePeriod,
  type Period,
  type Profile,
  toPeriod,
  writesOptionalInfo,
} from "./profile";
import styles from "./profile.module.css";
import { useNickname } from "./use-nickname";
import { useReference } from "./use-reference";

/** 프로필 수정. */
export function ProfileEditPage() {
  const router = useRouter();
  const { session, reload } = useSession();
  const { status } = session;

  useEffect(() => {
    // 로그인이 끝나면 저장할 수 없다. 내 정보의 가입 안내로 돌아간다.
    if (status !== "guest" && status !== "profileRequired") return;
    void clearLayers().then(() => router.replace("/me"));
  }, [status, router]);

  if (session.status === "member") return <EditForm profile={session.profile} />;
  return (
    <PageLayout title="프로필 수정">
      {session.status === "error" ? (
        <LoadError message={session.message} onRetry={reload} />
      ) : (
        <Loading />
      )}
    </PageLayout>
  );
}

function EditForm({ profile }: { profile: Profile }) {
  const router = useRouter();
  const showToast = useToast();
  const { setProfile } = useSession();
  // 고치는 동안 내 정보를 다시 불러와도 처음 값과 비교한다.
  const [before] = useState(profile);
  const nickname = useNickname(before.nickname);
  const [level, setLevel] = useState(before.skillLevel);
  const [gender, setGender] = useState(before.gender);
  const [areas, setAreas] = useState(() => before.areas.map(({ code }) => code));
  const [career, setCareer] = useState(() => toPeriod(before.careerMonths));
  const [lesson, setLesson] = useState(() => toPeriod(before.lessonMonths));
  const [introduction, setIntroduction] = useState(before.introduction ?? "");
  const [introductionError, setIntroductionError] = useState<string | null>(null);
  const [consented, setConsented] = useState(false);
  const [sheet, setSheet] = useState<"level" | "areas" | "leave" | null>(null);
  const [draftAreas, setDraftAreas] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const careerPeriod = parsePeriod(career);
  const lessonPeriod = parsePeriod(lesson);
  const periodError = Boolean(careerPeriod.error || lessonPeriod.error);
  const changes = changesFrom(before, {
    nickname: nickname.value,
    skillLevel: level,
    gender,
    areaCodes: areas,
    careerMonths: careerPeriod.value,
    lessonMonths: lessonPeriod.value,
    introduction: introduction.trim() || null,
  });
  // 잘못 적은 기간도 바뀐 것으로 봐야 저장을 눌러 이유를 볼 수 있다.
  const dirty = periodError || Object.keys(changes).length > 0;

  // 브라우저에서 뒤로 가거나 탭을 닫을 때 고친 내용이 사라지지 않게 한다.
  useEffect(() => {
    if (!dirty) return;
    const removeLayer = addLayer(() => setSheet("leave"));
    const onBeforeUnload = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => {
      removeLayer();
      window.removeEventListener("beforeunload", onBeforeUnload);
    };
  }, [dirty]);

  /** 고친 값을 넣고 지난 오류를 지운다. */
  const edit =
    <T,>(set: (value: T) => void) =>
    (value: T) => {
      set(value);
      setError(null);
      setIntroductionError(null);
    };

  const leave = async () => {
    await clearLayers();
    router.replace("/me");
  };

  const showError = (error: unknown) => {
    if (error instanceof ApiError) {
      const rejected =
        error.code === "NICKNAME_DUPLICATED" ? error.message : error.fields.nickname;
      if (rejected) nickname.reject(rejected);
      setIntroductionError(error.fields.introduction ?? null);
    }
    setError(errorMessage(error));
  };

  const save = async () => {
    if (periodError) return setError("구력과 레슨 기간을 확인해 주세요");
    const needsConsent = !before.optionalInfoConsent && writesOptionalInfo(changes);
    if (needsConsent && !consented) return setError("선택 정보를 저장하려면 동의해 주세요");

    setLoading(true);
    setError(null);
    try {
      if (!(await nickname.validate())) {
        setError("닉네임을 확인해 주세요");
      } else {
        const saved = await request<Member>("PATCH", "/api/members/me/profile", {
          ...changes,
          ...(needsConsent && { optionalInfoConsent: { version: OPTIONAL_INFO_VERSION } }),
        });
        setProfile(saved);
        showToast("프로필을 저장했어요");
        await leave();
        return;
      }
    } catch (error) {
      showError(error);
    }
    setLoading(false);
  };

  const { data: groups } = useReference<AreaGroup[]>("/api/areas");
  const names = new Map(
    [
      ...before.areas,
      ...(groups ?? []).flatMap(({ sido, areas }) => areas.map((area) => ({ ...area, sido }))),
    ].map((area) => [area.code, areaLabel(area)]),
  );

  return (
    <PageLayout
      title="프로필 수정"
      onBack={() => {
        if (loading) return;
        if (dirty) setSheet("leave");
        else void leave();
      }}
      error={error}
      footer={
        <AppButton
          loading={loading}
          disabledReason={dirty ? undefined : "바뀐 내용이 없어요"}
          onClick={save}
        >
          저장하기
        </AppButton>
      }
    >
      <div className={styles.form}>
        <NicknameField nickname={nickname} onChange={edit(nickname.change)} />
        <PickRow
          label="급수 (자가 신고)"
          value={levelLabel(level)}
          leading={<GradeBadge grade={gradeOf(level)} />}
          onClick={() => setSheet("level")}
        />
        <PickRow
          label="선호 동네"
          value={areas.map((code) => names.get(code) ?? code).join(", ")}
          onClick={() => {
            setDraftAreas(areas);
            setSheet("areas");
          }}
        />
        <GenderPicker selected={gender} onSelect={edit(setGender)} />

        <div className={styles.optional}>
          <h2 className={styles.section}>선택 정보</h2>
          {/* 이 문구를 바꾸면 OPTIONAL_INFO_VERSION도 바꾼다. */}
          <p className={styles.note}>
            구력, 레슨 기간, 소개는 상대가 함께 칠 사람을 알아보는 데 써요. 탈퇴할 때까지 보관하고,
            언제든 고치거나 지울 수 있어요. 적지 않아도 서비스를 이용할 수 있어요.
          </p>
          {!before.optionalInfoConsent && (
            <AppCheckbox checked={consented} onChange={edit(setConsented)}>
              선택 정보를 저장하는 데 동의해요
            </AppCheckbox>
          )}
        </div>
        <PeriodField
          label="구력"
          period={career}
          onChange={edit(setCareer)}
          error={careerPeriod.error}
        />
        <PeriodField
          label="레슨 기간"
          helper="받은 적이 없으면 0으로 적어 주세요"
          period={lesson}
          onChange={edit(setLesson)}
          error={lessonPeriod.error}
        />
        <AppTextField
          label="소개"
          rows={4}
          maxLength={MAX_INTRODUCTION}
          value={introduction}
          onChange={edit(setIntroduction)}
          error={introductionError}
        />
      </div>

      <AppBottomSheet
        open={sheet === "level"}
        onClose={() => setSheet(null)}
        title="급수를 골라 주세요"
      >
        <LevelPicker
          selected={level}
          onSelect={(level) => {
            edit(setLevel)(level);
            setSheet(null);
          }}
        />
      </AppBottomSheet>
      <AppBottomSheet
        open={sheet === "areas"}
        onClose={() => setSheet(null)}
        title="주로 어디서 치나요?"
        footer={
          <AppButton
            disabledReason={
              draftAreas.length === 0 ? "동네를 한 곳 이상 골라 주세요" : undefined
            }
            onClick={() => {
              edit(setAreas)(draftAreas);
              setSheet(null);
            }}
          >
            고르기
          </AppButton>
        }
      >
        <AreaPicker selected={draftAreas} onChange={setDraftAreas} />
      </AppBottomSheet>
      <ConfirmSheet
        open={sheet === "leave"}
        onClose={() => setSheet(null)}
        title="저장하지 않고 나갈까요?"
        confirmLabel="나가기"
        onConfirm={leave}
      >
        <p>고친 내용이 사라져요.</p>
      </ConfirmSheet>
    </PageLayout>
  );
}

function PickRow({
  label,
  value,
  leading,
  onClick,
}: {
  label: string;
  value: string;
  leading?: React.ReactNode;
  onClick: () => void;
}) {
  const id = useId();
  return (
    <div>
      <p id={`${id}-label`} className={styles.pickLabel}>
        {label}
      </p>
      <button
        type="button"
        className={styles.pick}
        aria-labelledby={`${id}-label ${id}-value ${id}-action`}
        onClick={onClick}
      >
        {leading && <span aria-hidden>{leading}</span>}
        <span id={`${id}-value`} className={styles.pickValue}>
          {value}
        </span>
        <span id={`${id}-action`} className={styles.pickAction}>
          바꾸기
        </span>
      </button>
    </div>
  );
}

function PeriodField({
  label,
  period,
  onChange,
  error,
  helper,
}: {
  label: string;
  period: Period;
  onChange: (period: Period) => void;
  error?: string;
  helper?: string;
}) {
  const digits = (value: string) => value.replace(/\D/g, "").slice(0, 2);
  return (
    <div className={styles.period}>
      <div className={styles.periodInputs}>
        <AppTextField
          label={`${label} (년)`}
          suffix="년"
          inputMode="numeric"
          value={period.years}
          onChange={(years) => onChange({ ...period, years: digits(years) })}
        />
        <AppTextField
          label={`${label} (개월)`}
          suffix="개월"
          inputMode="numeric"
          value={period.months}
          onChange={(months) => onChange({ ...period, months: digits(months) })}
        />
      </div>
      <p className={error ? styles.error : styles.note} aria-live="polite">
        {error ?? helper}
      </p>
    </div>
  );
}
