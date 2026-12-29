import styles from "./GradeBadge.module.css";

export type Grade = "beginner" | "d" | "c" | "b" | "a" | "s";

const LABELS: Record<Grade, { label: string; short: string }> = {
  beginner: { label: "초심", short: "초" },
  d: { label: "D", short: "D" },
  c: { label: "C", short: "C" },
  b: { label: "B", short: "B" },
  a: { label: "A", short: "A" },
  s: { label: "S", short: "S" },
};

/** 급수 한 개. 초심은 `초`로 줄여 보여주고 화면 낭독기에는 `초심`으로 읽힌다. */
export function GradeBadge({ grade }: { grade: Grade }) {
  const { label, short } = LABELS[grade];

  return (
    <span role="img" aria-label={label} className={`${styles.badge} ${styles[grade]}`}>
      {short}
    </span>
  );
}
