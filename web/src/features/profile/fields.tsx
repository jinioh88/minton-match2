"use client";

import { AppChip, ChipGroup } from "@/components/AppChip";
import { AppTextField } from "@/components/AppTextField";
import { GradeBadge } from "@/components/GradeBadge";
import { LoadError } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { type Area, type Gender, GENDERS, gradeOf, MAX_AREAS, MAX_NICKNAME, type SkillLevel } from "./profile";
import styles from "./profile.module.css";
import type { NicknameState } from "./use-nickname";
import { useReference } from "./use-reference";

export function NicknameField({
  nickname,
  onChange = nickname.change,
}: {
  nickname: NicknameState;
  onChange?: (value: string) => void;
}) {
  return (
    <AppTextField
      label="닉네임"
      value={nickname.value}
      onChange={onChange}
      maxLength={MAX_NICKNAME}
      error={nickname.error}
      helper={
        nickname.available
          ? "쓸 수 있는 닉네임이에요"
          : `한글, 영문, 숫자로 2~${MAX_NICKNAME}자`
      }
    />
  );
}

export function GenderPicker({
  selected,
  onSelect,
}: {
  selected: Gender | null;
  onSelect: (gender: Gender) => void;
}) {
  return (
    <ChipGroup label="성별">
      {Object.entries(GENDERS).map(([gender, label]) => (
        <AppChip
          key={gender}
          selected={gender === selected}
          onClick={() => onSelect(gender as Gender)}
        >
          {label}
        </AppChip>
      ))}
    </ChipGroup>
  );
}

type LevelInfo = { level: SkillLevel; label: string; description: string };

/** 급수를 설명과 함께 고른다. 안내 문구는 `docs/product/03-skill-levels.md`를 따른다. */
export function LevelPicker({
  selected,
  onSelect,
}: {
  selected: SkillLevel | null;
  onSelect: (level: SkillLevel) => void;
}) {
  const { data, error, retry } = useReference<LevelInfo[]>("/api/skill-levels");
  if (error) return <LoadError message={error} onRetry={retry} />;
  if (!data) return <Loading />;
  return (
    <div className={styles.fields}>
      <p className={styles.note}>대회 이력을 기준으로 골라 주세요.</p>
      <ul className={styles.levels}>
        {data.map(({ level, label, description }) => (
          <li key={level}>
            <button
              type="button"
              className={styles.level}
              aria-pressed={level === selected}
              onClick={() => onSelect(level)}
            >
              <span aria-hidden>
                <GradeBadge grade={gradeOf(level)} />
              </span>
              <span>
                <strong className={styles.levelName}>{label}</strong>{" "}
                <span className={styles.note}>{description}</span>
              </span>
            </button>
          </li>
        ))}
      </ul>
      <p className={styles.note}>급수는 나중에 바꿀 수 있고, 바꾼 날짜는 주최자에게 보여요.</p>
    </div>
  );
}

export type AreaGroup = { sido: string; areas: { code: string; name: string }[] };

/** 고를 수 있는 동네를 시별로 나눠 보여준다. */
export function AreaChips({
  selected,
  onToggle,
}: {
  selected: string[];
  onToggle: (area: Area) => void;
}) {
  const { data, error, retry } = useReference<AreaGroup[]>("/api/areas");
  if (error) return <LoadError message={error} onRetry={retry} />;
  if (!data) return <Loading />;
  return (
    <div className={styles.fields}>
      {data.map(({ sido, areas }) => (
        <ChipGroup key={sido} label={sido}>
          {areas.map(({ code, name }) => (
            <AppChip
              key={code}
              selected={selected.includes(code)}
              onClick={() => onToggle({ code, name, sido })}
            >
              {name}
            </AppChip>
          ))}
        </ChipGroup>
      ))}
    </div>
  );
}

/** 동네를 세 곳까지 고른다. */
export function AreaPicker({
  selected,
  onChange,
}: {
  selected: string[];
  onChange: (codes: string[]) => void;
}) {
  const full = selected.length >= MAX_AREAS;
  const toggle = (code: string) => {
    if (selected.includes(code)) onChange(selected.filter((item) => item !== code));
    else if (!full) onChange([...selected, code]);
  };
  return (
    <div className={styles.fields}>
      <p className={styles.note} aria-live="polite">
        {full
          ? `${MAX_AREAS}곳을 모두 골랐어요. 바꾸려면 고른 동네를 눌러 빼 주세요.`
          : `${MAX_AREAS}곳까지 고를 수 있어요. (${selected.length}/${MAX_AREAS})`}
      </p>
      <AreaChips selected={selected} onToggle={({ code }) => toggle(code)} />
    </div>
  );
}
