"use client";

import { useEffect, useId, useRef } from "react";
import { AppBottomSheet } from "./AppBottomSheet";
import styles from "./AppPickField.module.css";

type Props = {
  label: string;
  /** 아직 고르지 않았으면 `null`이다. 그때는 `hint`를 보여준다. */
  value: string | null;
  hint?: string;
  leading?: React.ReactNode;
  onClick: () => void;
};

/** 이름표와 고른 값. 누르면 고르는 창을 연다. */
export function AppPickField({ label, value, hint = "고르기", leading, onClick }: Props) {
  const id = useId();
  return (
    <div className={styles.field}>
      <p id={`${id}-label`} className={styles.label}>
        {label}
      </p>
      <button
        type="button"
        className={styles.pick}
        aria-haspopup="dialog"
        aria-labelledby={`${id}-label ${id}-value`}
        onClick={onClick}
      >
        {leading && <span aria-hidden>{leading}</span>}
        <span id={`${id}-value`} className={`${styles.value} ${value === null ? styles.hint : ""}`}>
          {value ?? hint}
        </span>
        <svg viewBox="0 0 24 24" aria-hidden>
          <path d="M6 9l6 6 6-6" />
        </svg>
      </button>
    </div>
  );
}

/** 목록에서 하나를 고르는 창. */
export function OptionSheet<T extends string | number>({
  open,
  onClose,
  title,
  options,
  selected,
  scrollTo,
  labelOf,
  leadingOf,
  onSelect,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  options: T[];
  selected: T | null;
  /** 고른 것이 없을 때 처음 보여줄 곳. */
  scrollTo?: T;
  labelOf: (option: T) => string;
  leadingOf?: (option: T) => React.ReactNode;
  onSelect: (option: T) => void;
}) {
  const target = useRef<HTMLButtonElement>(null);
  const shown = selected ?? scrollTo;

  useEffect(() => {
    if (open) target.current?.scrollIntoView({ block: "center" });
  }, [open]);

  return (
    <AppBottomSheet open={open} onClose={onClose} title={title}>
      <ul>
        {options.map((option) => (
          <li key={option}>
            <button
              ref={option === shown ? target : undefined}
              type="button"
              className={styles.option}
              aria-pressed={option === selected}
              onClick={() => onSelect(option)}
            >
              {leadingOf && <span aria-hidden>{leadingOf(option)}</span>}
              {labelOf(option)}
            </button>
          </li>
        ))}
      </ul>
    </AppBottomSheet>
  );
}
