import { useId } from "react";
import styles from "./AppTextField.module.css";

type Props = {
  label: string;
  value: string;
  onChange: (value: string) => void;
  error?: string | null;
  helper?: string;
  /** 입력창 오른쪽의 단위. */
  suffix?: string;
  disabled?: boolean;
  maxLength?: number;
  /** 2줄 이상이면 여러 줄 입력창이 된다. */
  rows?: number;
  inputMode?: "text" | "numeric";
  /** 적는 방법의 예. 이름표를 대신하지 않는다. */
  placeholder?: string;
};

/** 이름표가 늘 보이는 입력창. 오류는 바로 아래에 적는다. */
export function AppTextField({
  label,
  value,
  onChange,
  error,
  helper,
  suffix,
  disabled,
  maxLength,
  rows = 1,
  inputMode,
  placeholder,
}: Props) {
  const id = useId();
  const noteId = `${id}-note`;
  const note = error || helper;
  const common = {
    id,
    value,
    disabled,
    maxLength,
    inputMode,
    placeholder,
    autoComplete: "off",
    className: styles.input,
    "aria-invalid": error ? true : undefined,
    "aria-describedby": note ? noteId : undefined,
    onChange: (event: { target: { value: string } }) => onChange(event.target.value),
  };

  return (
    <div className={styles.field}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <div className={styles.box}>
        {rows > 1 ? <textarea {...common} rows={rows} /> : <input {...common} type="text" />}
        {suffix && (
          <span className={styles.suffix} aria-hidden>
            {suffix}
          </span>
        )}
      </div>
      <div className={styles.notes}>
        <p id={noteId} className={error ? styles.error : styles.helper} aria-live="polite">
          {note}
        </p>
        {maxLength !== undefined && (
          <span className={styles.helper} aria-hidden>
            {value.length}/{maxLength}
          </span>
        )}
      </div>
    </div>
  );
}
