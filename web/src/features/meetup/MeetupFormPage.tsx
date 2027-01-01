"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { AppBottomSheet, ConfirmSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { AppChip, ChipGroup } from "@/components/AppChip";
import { AppPickField, OptionSheet } from "@/components/AppPickField";
import { AppStepper } from "@/components/AppStepper";
import { AppTextField } from "@/components/AppTextField";
import { useToast } from "@/components/AppToast";
import { GradeBadge } from "@/components/GradeBadge";
import { ErrorText, PageLayout } from "@/components/PageLayout";
import { StepProgress } from "@/components/StepProgress";
import { MemberGate } from "@/features/auth/MemberGate";
import { AreaChips } from "@/features/profile/fields";
import { areaLabel, gradeOf, levelLabel, type Profile } from "@/features/profile/profile";
import { ApiError, errorMessage, request } from "@/lib/api-client";
import { clearDraft, loadDraft, saveDraft } from "@/lib/drafts";
import { addLayer, clearLayers } from "@/lib/history-layers";
import { dateLabel, koreaDay, weekdayLabel } from "@/lib/korea-time";
import { canGoBack } from "@/lib/navigation";
import {
  addSlot,
  emptyDraft,
  endOptions,
  feeError,
  isEmpty,
  MAX_DESCRIPTION,
  MAX_PLACE,
  MAX_RESERVED,
  MAX_SLOTS,
  type MeetupDraft,
  minuteLabel,
  pickDay,
  pickStart,
  placeError,
  previewCard,
  scheduleError,
  slotError,
  startOptions,
  toRequest,
} from "./draft";
import styles from "./form.module.css";
import { dropMeetupLists } from "./list";
import {
  GENDER_CONDITIONS,
  type GenderCondition,
  LEVELS,
  MATCH_TYPES,
  type MatchType,
  MAX_MEETUP_DAYS,
  type MeetupType,
  TYPES,
} from "./meetup";
import { MeetupCalendar } from "./MeetupCalendar";
import { MeetupCard } from "./MeetupCard";
import { SlotEditor } from "./SlotEditor";

const PATH = "/meetups/new";
const DRAFT = "meetup";
const STEPS = 3;
const TYPE_NOTES: Record<MeetupType, string> = {
  PERSONAL: "그날 함께 칠 사람을 모아요.",
  CLUB_GUEST: "정기 모임에 게스트를 초대해요.",
};
const SCHEDULE_FIELDS = ["type", "startAt", "endAt", "areaCode", "placeName"];
const SCHEDULE_CODES = [
  "AREA_NOT_FOUND",
  "MEETUP_DATE_OUT_OF_RANGE",
  "MEETUP_DURATION_INVALID",
  "MEETUP_TIME_UNIT_INVALID",
];

/** 모임 열기(A08). 일시와 장소, 급수와 인원, 비용과 조건의 세 단계다. */
export function MeetupFormPage() {
  return (
    <MemberGate title="모임 열기" from={PATH}>
      {/* 다른 회원으로 바뀌면 앞사람이 적던 내용을 버리고 새로 시작한다. */}
      {(profile) => <MeetupForm key={profile.memberId} me={profile} />}
    </MemberGate>
  );
}

type Sheet = "day" | "start" | "end" | "area" | "leave" | null;

function MeetupForm({ me }: { me: Profile }) {
  const router = useRouter();
  const showToast = useToast();
  const [draft, setDraft] = useState(
    () => loadDraft<MeetupDraft>(DRAFT, me.memberId) ?? emptyDraft(),
  );
  const [sheet, setSheet] = useState<Sheet>(null);
  const [existing, setExisting] = useState<number | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<{ place?: string; fee?: string }>({});
  const finished = useRef(false);

  const { step } = draft;
  const area = draft.area ?? me.areas[0] ?? null;
  const today = koreaDay();

  useEffect(() => {
    if (finished.current) return;
    if (isEmpty(draft)) clearDraft(DRAFT);
    else saveDraft(DRAFT, me.memberId, draft, [PATH]);
  }, [draft, me.memberId]);

  useEffect(() => {
    window.scrollTo(0, 0);
  }, [step]);

  /** 값을 바꾸고 지난 오류를 지운다. */
  const change = (patch: Partial<MeetupDraft>) => {
    setDraft((before) => ({ ...before, ...patch }));
    setError(null);
  };

  const goTo = (step: number, message: string | null = null) => {
    setDraft((before) => ({ ...before, step }));
    setError(message);
  };

  const leave = async () => {
    finished.current = true;
    clearDraft(DRAFT);
    await clearLayers();
    if (canGoBack()) router.back();
    else router.replace("/");
  };

  const back = () => {
    if (loading) return;
    if (step > 0) goTo(step - 1);
    else if (isEmpty(draft)) void leave();
    else setSheet("leave");
  };

  // 브라우저의 뒤로 가기도 화면의 뒤로 버튼과 같게 한다. 로그인을 거쳐 왔어도 찾기로 나간다.
  const onBack = useRef(back);
  useEffect(() => {
    onBack.current = back;
  });
  useEffect(() => {
    const layers = Array.from({ length: step + 1 }, () => addLayer(() => onBack.current()));
    return () => layers.forEach((remove) => remove());
  }, [step]);

  const finish = async (id: number, created: boolean) => {
    finished.current = true;
    clearDraft(DRAFT);
    dropMeetupLists();
    if (created) showToast("모임을 열었어요");
    await clearLayers();
    router.replace(`/m/${id}`);
  };

  /** 고칠 항목이 있는 단계로 돌아가 이유를 보여준다. 적은 내용은 그대로 둔다. */
  const showError = (error: unknown) => {
    if (!(error instanceof ApiError)) return setError(errorMessage(error));
    const { code, fields } = error;
    const [field, reason] = Object.entries(fields)[0] ?? [];
    const message = reason ?? error.message;
    const about = (names: string[]) => names.some((name) => field?.startsWith(name));
    setFieldErrors({ place: fields.placeName, fee: fields.feeWon });
    if (about(SCHEDULE_FIELDS) || SCHEDULE_CODES.includes(code)) goTo(0, message);
    else if (about(["slots", "reservedMembers"]) || code.startsWith("SLOT_RANGE_")) goTo(1, message);
    else setError(message);
  };

  const submit = async () => {
    // 미리보기를 보는 동안 시작 시각이 지났을 수 있다.
    const late = scheduleError(draft, area);
    if (late || !area) return goTo(0, late);
    const body = toRequest(draft, area);
    const content = JSON.stringify(body);
    setLoading(true);
    setError(null);
    try {
      const { meetupId } = await request<{ meetupId: number }>("POST", "/api/meetups", body);
      return await finish(meetupId, true);
    } catch (error) {
      if (error instanceof ApiError && error.code === "MEETUP_DUPLICATED" && error.meetupId) {
        // 앞서 답을 받지 못한 것이 올라가 있었으면 바로 연다.
        if (draft.unconfirmed === content) return await finish(error.meetupId, true);
        setExisting(error.meetupId);
      } else {
        // 서버는 받았는데 답만 놓쳤을 수 있다.
        if (error instanceof ApiError && (error.status === 0 || error.status >= 500)) {
          setDraft((before) => ({ ...before, unconfirmed: content }));
        }
        showError(error);
      }
    }
    setLoading(false);
  };

  const next = () => {
    if (step === 0) {
      const place = placeError(draft);
      const message = scheduleError(draft, area) ?? place;
      setFieldErrors({ place: place ?? undefined });
      if (message) setError(message);
      else goTo(1);
    } else if (step === 1) {
      const message = slotError(draft.slots, true);
      if (message) setError(message);
      else goTo(2);
    } else {
      const fee = feeError(draft);
      setFieldErrors({ fee: fee ?? undefined });
      if (fee) setError(fee);
      else void submit();
    }
  };

  const rangeError = slotError(draft.slots);
  const close = () => setSheet(null);

  return (
    <PageLayout
      title="모임 열기"
      onBack={back}
      error={error}
      footer={
        <AppButton loading={loading} onClick={next}>
          {step < STEPS - 1 ? "다음" : "모집 시작하기"}
        </AppButton>
      }
    >
      <StepProgress label="모임 열기" step={step} count={STEPS} />
      {step === 0 && (
        <div className={styles.form}>
          <h2 className={styles.display}>언제, 어디서 치나요?</h2>
          <div className={styles.group}>
            <ChipGroup label="유형">
              {(Object.keys(TYPES) as MeetupType[]).map((type) => (
                <AppChip key={type} selected={draft.type === type} onClick={() => change({ type })}>
                  {TYPES[type]}
                </AppChip>
              ))}
            </ChipGroup>
            <p className={styles.note}>{TYPE_NOTES[draft.type]}</p>
          </div>
          <AppPickField
            label="날짜"
            value={draft.day && `${dateLabel(draft.day)} (${weekdayLabel(draft.day)})`}
            hint="날짜를 골라 주세요"
            onClick={() => setSheet("day")}
          />
          <div className={styles.pair}>
            <AppPickField
              label="시작"
              value={draft.start === null ? null : minuteLabel(draft.start)}
              onClick={() => {
                if (startOptions(draft.day).length > 0) setSheet("start");
                else setError("오늘은 남은 시각이 없어요. 다른 날을 골라 주세요");
              }}
            />
            <AppPickField
              label="종료"
              value={draft.end === null ? null : minuteLabel(draft.end)}
              onClick={() => {
                if (draft.start !== null) setSheet("end");
                else setError("시작 시각을 먼저 골라 주세요");
              }}
            />
          </div>
          <AppPickField
            label="지역"
            value={area && areaLabel(area)}
            hint="동네를 골라 주세요"
            onClick={() => setSheet("area")}
          />
          <AppTextField
            label="체육관과 코트"
            placeholder="예: 한빛체육관 2번 코트"
            maxLength={MAX_PLACE}
            value={draft.place}
            error={fieldErrors.place}
            onChange={(place) => {
              change({ place });
              setFieldErrors({});
            }}
          />
        </div>
      )}
      {step === 1 && (
        <div className={styles.form}>
          <div className={styles.group}>
            <h2 className={styles.display}>
              어떤 급수가
              <br />몇 명 필요한가요?
            </h2>
            <p className={styles.note}>
              급수별로 자리를 나누면 비슷한 실력끼리 재미있게 칠 수 있어요.
            </p>
          </div>
          <div className={styles.group}>
            {draft.slots.map((slot, index) => (
              <SlotEditor
                key={slot.key}
                index={index}
                slot={slot}
                onChange={(changed) =>
                  change({
                    slots: draft.slots.map((item) => (item.key === slot.key ? changed : item)),
                  })
                }
                onRemove={
                  draft.slots.length === 1
                    ? undefined
                    : () => change({ slots: draft.slots.filter(({ key }) => key !== slot.key) })
                }
              />
            ))}
            {/* 버튼을 누르기 전에도 바로 알린다. */}
            {rangeError && rangeError !== error && <ErrorText>{rangeError}</ErrorText>}
            {draft.slots.length < MAX_SLOTS && (
              <AppButton kind="secondary" onClick={() => change({ slots: addSlot(draft.slots) })}>
                급수 구간 추가
              </AppButton>
            )}
          </div>
          <div className={styles.group}>
            <h3 className={styles.section}>이미 함께하기로 한 사람</h3>
            <p className={styles.note}>
              나({levelLabel(me.skillLevel)})는 자동으로 포함돼요. 자리 수에는 들어가지 않아요.
            </p>
            {LEVELS.map((level) => (
              <div key={level} className={styles.reserved}>
                <span aria-hidden>
                  <GradeBadge grade={gradeOf(level)} />
                </span>
                <span aria-hidden className={styles.reservedName}>
                  {levelLabel(level)}
                </span>
                <AppStepper
                  label={`${levelLabel(level)} 급수`}
                  value={draft.reserved[level] ?? 0}
                  min={0}
                  max={MAX_RESERVED}
                  onChange={(count) => change({ reserved: { ...draft.reserved, [level]: count } })}
                />
              </div>
            ))}
          </div>
        </div>
      )}
      {step === 2 && (
        <div className={styles.form}>
          <h2 className={styles.display}>마지막으로 확인해요</h2>
          <div className={styles.group}>
            <div className={styles.fee}>
              <div className={styles.feeInput}>
                <AppTextField
                  label="1인 참가비"
                  suffix="원"
                  inputMode="numeric"
                  disabled={draft.free}
                  value={draft.fee}
                  onChange={(fee) => {
                    change({ fee: fee.replace(/\D/g, "").slice(0, 7) });
                    setFieldErrors({});
                  }}
                />
              </div>
              <AppChip
                selected={draft.free}
                onClick={() => {
                  change({ free: !draft.free, fee: "" });
                  setFieldErrors({});
                }}
              >
                무료
              </AppChip>
            </div>
            {fieldErrors.fee ? (
              fieldErrors.fee !== error && <ErrorText>{fieldErrors.fee}</ErrorText>
            ) : (
              <p className={styles.note}>
                {draft.free ? "무료로 보여요" : "비워 두면 ‘참가비 미입력’으로 보여요"}
              </p>
            )}
          </div>
          <ChipGroup label="성별 조건">
            {(Object.keys(GENDER_CONDITIONS) as GenderCondition[]).map((gender) => (
              <AppChip
                key={gender}
                selected={draft.gender === gender}
                onClick={() => change({ gender })}
              >
                {GENDER_CONDITIONS[gender]}
              </AppChip>
            ))}
          </ChipGroup>
          <ChipGroup label="경기 종류 (선택)">
            {(Object.keys(MATCH_TYPES) as MatchType[]).map((type) => {
              const selected = draft.matchTypes.includes(type);
              return (
                <AppChip
                  key={type}
                  selected={selected}
                  onClick={() =>
                    change({
                      matchTypes: selected
                        ? draft.matchTypes.filter((item) => item !== type)
                        : [...draft.matchTypes, type],
                    })
                  }
                >
                  {MATCH_TYPES[type]}
                </AppChip>
              );
            })}
          </ChipGroup>
          <AppTextField
            label="한마디 (선택)"
            rows={4}
            maxLength={MAX_DESCRIPTION}
            placeholder="준비물, 주차, 분위기를 알려 주세요"
            helper="누구나 볼 수 있고 검색에도 나와요. 연락처는 적지 마세요"
            value={draft.description}
            onChange={(description) => change({ description })}
          />
          <section className={styles.group}>
            <h3 className={styles.section}>이렇게 보여요</h3>
            {area && <MeetupCard card={previewCard(draft, area, me.skillLevel)} />}
          </section>
        </div>
      )}

      <AppBottomSheet open={sheet === "day"} onClose={close} title="날짜 선택">
        <MeetupCalendar
          today={today}
          selected={draft.day}
          onSelect={(day) => {
            change(pickDay(draft, day));
            close();
          }}
        />
        <p className={styles.note}>오늘부터 {MAX_MEETUP_DAYS}일 뒤까지 고를 수 있어요.</p>
      </AppBottomSheet>
      <OptionSheet
        open={sheet === "start"}
        onClose={close}
        title="시작 시각"
        options={startOptions(draft.day)}
        selected={draft.start}
        scrollTo={9 * 60}
        labelOf={minuteLabel}
        onSelect={(start) => {
          change(pickStart(start));
          close();
        }}
      />
      <OptionSheet
        open={sheet === "end"}
        onClose={close}
        title="종료 시각"
        options={draft.start === null ? [] : endOptions(draft.start)}
        selected={draft.end}
        labelOf={minuteLabel}
        onSelect={(end) => {
          change({ end });
          close();
        }}
      />
      <AppBottomSheet open={sheet === "area"} onClose={close} title="어느 동네에서 치나요?">
        <AreaChips
          selected={area ? [area.code] : []}
          onToggle={(area) => {
            change({ area });
            close();
          }}
        />
      </AppBottomSheet>
      <ConfirmSheet
        open={sheet === "leave"}
        onClose={close}
        title="모임 열기를 그만둘까요?"
        confirmLabel="나가기"
        onConfirm={leave}
      >
        <p>적은 내용이 사라져요.</p>
      </ConfirmSheet>
      <AppBottomSheet
        open={existing !== null}
        onClose={() => setExisting(null)}
        title="이미 연 모임이 있어요"
        footer={
          <AppButton onClick={() => existing !== null && void finish(existing, false)}>
            모임 보기
          </AppButton>
        }
      >
        <p>
          같은 시각, 같은 장소에 연 모임이 이미 있어요. 그 모임을 보여 드릴게요. 지금 적은 내용은
          저장되지 않아요.
        </p>
      </AppBottomSheet>
    </PageLayout>
  );
}
