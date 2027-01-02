"use client";

import { useState } from "react";
import { AppChip } from "@/components/AppChip";
import { AppPickField, OptionSheet } from "@/components/AppPickField";
import { AppStepper } from "@/components/AppStepper";
import { GradeBadge } from "@/components/GradeBadge";
import { gradeOf, levelLabel } from "@/features/profile/profile";
import { MAX_CAPACITY, type SlotDraft } from "./draft";
import { LEVELS } from "./meetup";
import styles from "./form.module.css";

/** 급수 구간 하나의 급수와 인원. 높은 급수를 왼쪽에 둔다. */
export function SlotEditor({
  index,
  slot,
  onChange,
  onRemove,
}: {
  index: number;
  slot: SlotDraft;
  onChange: (slot: SlotDraft) => void;
  /** 구간이 하나뿐이면 지울 수 없다. */
  onRemove?: () => void;
}) {
  const [picking, setPicking] = useState<"high" | "low" | null>(null);
  const name = `${index + 1}번째 구간`;
  const taken = slot.taken ?? 0;

  return (
    <div role="group" aria-label={name} className={styles.slot}>
      <div className={styles.pair}>
        <AppPickField
          label="높은 급수"
          value={slot.high && levelLabel(slot.high)}
          onClick={() => setPicking("high")}
        />
        <AppPickField
          label="낮은 급수"
          value={slot.low && levelLabel(slot.low)}
          onClick={() => setPicking("low")}
        />
      </div>
      <div className={styles.slotFoot}>
        <AppStepper
          label={`${name} 인원`}
          value={slot.capacity}
          min={Math.max(1, taken)}
          max={MAX_CAPACITY}
          onChange={(capacity) => onChange({ ...slot, capacity })}
        />
        {onRemove && taken === 0 && (
          <AppChip selected={false} onClick={onRemove}>
            삭제
          </AppChip>
        )}
      </div>
      {taken > 0 && (
        <p className={styles.note}>
          이미 {taken}명을 승인했어요
          {onRemove && (
            <>
              <br />
              승인한 사람이 있어 지울 수 없어요
            </>
          )}
        </p>
      )}
      <OptionSheet
        open={picking !== null}
        onClose={() => setPicking(null)}
        title={picking === "low" ? "낮은 급수" : "높은 급수"}
        options={LEVELS}
        selected={picking === "low" ? slot.low : slot.high}
        labelOf={levelLabel}
        leadingOf={(level) => <GradeBadge grade={gradeOf(level)} />}
        onSelect={(level) => {
          // 한 급수만 모을 때 두 번 고르지 않게 한다.
          onChange(
            picking === "high"
              ? { ...slot, high: level, low: slot.low ?? level }
              : { ...slot, low: level },
          );
          setPicking(null);
        }}
      />
    </div>
  );
}
