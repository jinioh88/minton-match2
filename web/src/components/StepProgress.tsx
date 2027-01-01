import styles from "./StepProgress.module.css";

/** 여러 단계 가운데 어디인지. `step`은 0부터 센다. */
export function StepProgress({
  label,
  step,
  count,
}: {
  label: string;
  step: number;
  count: number;
}) {
  return (
    <div
      role="progressbar"
      aria-label={label}
      aria-valuemin={1}
      aria-valuemax={count}
      aria-valuenow={step + 1}
      aria-valuetext={`${count}단계 중 ${step + 1}단계`}
      className={styles.progress}
    >
      <span style={{ width: `${((step + 1) / count) * 100}%` }} />
    </div>
  );
}
