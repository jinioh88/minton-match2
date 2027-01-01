"use client";

import { useState } from "react";
import { AppBottomSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { AppChip, ChipGroup, ChipRow } from "@/components/AppChip";
import { LEVELS, type MeetupType, TYPES } from "@/features/meetup/meetup";
import { MeetupCalendar } from "@/features/meetup/MeetupCalendar";
import { AreaChips, type AreaGroup } from "@/features/profile/fields";
import { levelLabel, type SkillLevel } from "@/features/profile/profile";
import { shortDate, weekdayLabel } from "@/lib/korea-time";
import { useResource } from "@/lib/use-resource";
import { calendarPath, detailCount, type Filter, quickDates, sameDate } from "./filter";
import styles from "./find.module.css";

const toggled = <T,>(values: T[], value: T) =>
  values.includes(value) ? values.filter((item) => item !== value) : [...values, value];

/** 찾기의 조건 두 줄. 고르면 바로 목록에 반영한다. */
export function FilterBar({
  filter,
  onChange,
  today,
  viewer,
  myLevel,
  areas,
}: {
  filter: Filter;
  onChange: (filter: Filter) => void;
  today: string;
  viewer: string | null;
  /** 회원의 급수. 비회원이면 `null`이다. */
  myLevel: SkillLevel | null;
  areas: AreaGroup[];
}) {
  const [sheet, setSheet] = useState<"day" | "areas" | "details" | null>(null);
  const [draft, setDraft] = useState(filter);
  const close = () => setSheet(null);
  const apply = (changes: Partial<Filter>) => {
    onChange({ ...filter, ...changes });
    close();
  };
  const open = (next: typeof sheet) => {
    setDraft(filter);
    setSheet(next);
  };

  const quick = quickDates(today);
  const { date } = filter;
  // 버튼으로 고를 수 있는 날이면 달력 쪽은 고르지 않은 것으로 보여준다.
  const picked = quick.some((item) => sameDate(item.date, date)) ? null : date;
  const count = detailCount(filter);

  return (
    <div className={styles.filters}>
      <ChipRow label="날짜">
        <AppChip selected={picked !== null} opensSheet onClick={() => open("day")}>
          {picked ? dateChip(picked) : "날짜 선택"}
        </AppChip>
        {quick.map((item) => {
          const selected = sameDate(item.date, date);
          return (
            <AppChip
              key={item.label}
              selected={selected}
              onClick={() => apply({ date: selected ? null : item.date })}
            >
              {item.label}
            </AppChip>
          );
        })}
      </ChipRow>
      <ChipRow label="조건">
        <AppChip selected={filter.areas.length > 0} opensSheet onClick={() => open("areas")}>
          {areaChip(filter.areas, areas)}
        </AppChip>
        {myLevel && (
          <AppChip
            selected={filter.onlyForMe}
            onClick={() =>
              // 급수 조건과 함께 쓰지 않는다.
              apply({
                onlyForMe: !filter.onlyForMe,
                levels: filter.onlyForMe ? filter.levels : [],
              })
            }
          >
            {`내 급수(${levelLabel(myLevel)})만`}
          </AppChip>
        )}
        <AppChip selected={count > 0} opensSheet onClick={() => open("details")}>
          {count > 0 ? `조건 ${count}` : "조건"}
        </AppChip>
      </ChipRow>

      <AppBottomSheet
        open={sheet === "day"}
        onClose={close}
        title="날짜 선택"
        footer={
          <AppButton kind="secondary" onClick={() => apply({ date: null })}>
            모든 날짜 보기
          </AppButton>
        }
      >
        <DayPicker
          filter={filter}
          today={today}
          viewer={viewer}
          onSelect={(day) => apply({ date: { from: day, to: day } })}
        />
      </AppBottomSheet>
      <AppBottomSheet
        open={sheet === "areas"}
        onClose={close}
        title="어느 동네를 볼까요?"
        footer={
          <>
            <AppButton kind="secondary" onClick={() => apply({ areas: [] })}>
              모든 동네
            </AppButton>
            <AppButton onClick={() => apply({ areas: draft.areas })}>모임 보기</AppButton>
          </>
        }
      >
        <AreaChips
          selected={draft.areas}
          onToggle={({ code }) => setDraft({ ...draft, areas: toggled(draft.areas, code) })}
        />
      </AppBottomSheet>
      <AppBottomSheet
        open={sheet === "details"}
        onClose={close}
        title="어떤 모임을 볼까요?"
        footer={
          <>
            <AppButton
              kind="secondary"
              onClick={() => apply({ levels: [], type: null, beginner: false })}
            >
              조건 지우기
            </AppButton>
            <AppButton
              onClick={() =>
                apply({
                  levels: draft.levels,
                  type: draft.type,
                  beginner: draft.beginner,
                  onlyForMe: filter.onlyForMe && draft.levels.length === 0,
                })
              }
            >
              모임 보기
            </AppButton>
          </>
        }
      >
        <div className={styles.details}>
          <ChipGroup label="급수">
            {LEVELS.map((level) => (
              <AppChip
                key={level}
                selected={draft.levels.includes(level)}
                onClick={() => setDraft({ ...draft, levels: toggled(draft.levels, level) })}
              >
                {levelLabel(level)}
              </AppChip>
            ))}
          </ChipGroup>
          <ChipGroup label="유형">
            {(Object.keys(TYPES) as MeetupType[]).map((type) => (
              <AppChip
                key={type}
                selected={draft.type === type}
                onClick={() => setDraft({ ...draft, type: draft.type === type ? null : type })}
              >
                {TYPES[type]}
              </AppChip>
            ))}
          </ChipGroup>
          <ChipGroup label="초심 자리가 남은 모임">
            <AppChip
              selected={draft.beginner}
              onClick={() => setDraft({ ...draft, beginner: !draft.beginner })}
            >
              초보 환영
            </AppChip>
          </ChipGroup>
        </div>
      </AppBottomSheet>
    </div>
  );
}

/** 창이 열려 있을 때만 그려져, 그때 모임이 있는 날을 읽는다. */
function DayPicker({
  filter,
  today,
  viewer,
  onSelect,
}: {
  filter: Filter;
  today: string;
  viewer: string | null;
  onSelect: (day: string) => void;
}) {
  const { data, error } = useResource<{ date: string; count: number }[]>(
    viewer,
    calendarPath(filter),
  );
  const { date } = filter;
  return (
    <>
      <MeetupCalendar
        today={today}
        selected={date && date.from === date.to ? date.from : null}
        counts={Object.fromEntries((data ?? []).map(({ date, count }) => [date, count]))}
        onSelect={onSelect}
      />
      <p className={styles.note} aria-live="polite">
        {error
          ? "모임이 있는 날을 불러오지 못했어요. 날짜는 고를 수 있어요."
          : "점이 있는 날에 모임이 있어요."}
      </p>
    </>
  );
}

function dateChip({ from, to }: NonNullable<Filter["date"]>): string {
  const label = (day: string) => `${shortDate(day)} (${weekdayLabel(day)})`;
  return from === to ? label(from) : `${label(from)}~${label(to)}`;
}

function areaChip(codes: string[], groups: AreaGroup[]): string {
  if (codes.length === 0) return "동네 선택";
  const first = groups.flatMap(({ areas }) => areas).find(({ code }) => codes.includes(code));
  if (!first) return `동네 ${codes.length}곳`;
  return codes.length === 1 ? first.name : `${first.name} 외 ${codes.length - 1}곳`;
}
