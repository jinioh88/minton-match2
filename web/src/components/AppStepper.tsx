import styles from "./AppStepper.module.css";

type Props = {
  /** 낭독기가 무엇의 인원인지 읽는 이름. */
  label: string;
  value: number;
  min: number;
  max: number;
  onChange: (value: number) => void;
};

/** 인원을 하나씩 줄이고 늘린다. 최소와 최대에서는 버튼을 막는다. */
export function AppStepper({ label, value, min, max, onChange }: Props) {
  const button = (name: string, sign: string, next: number) => {
    const blocked = next < min || next > max;
    return (
      <button
        type="button"
        className={styles.button}
        aria-label={`${label} ${name}`}
        // disabled를 쓰면 누르던 버튼에서 초점이 사라진다.
        aria-disabled={blocked || undefined}
        onClick={() => {
          if (!blocked) onChange(next);
        }}
      >
        {sign}
      </button>
    );
  };
  return (
    <div className={styles.stepper}>
      {button("줄이기", "−", value - 1)}
      <span className={styles.value} aria-live="polite">
        <span className="visually-hidden">{label} </span>
        {value}명
      </span>
      {button("늘리기", "+", value + 1)}
    </div>
  );
}
