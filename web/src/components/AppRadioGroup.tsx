import { useId } from "react";
import styles from "./AppCheckbox.module.css";

/** 한 줄에 하나씩 놓고 하나만 고른다. 처음에는 고른 것이 없을 수 있다. */
export function AppRadioGroup<T extends string>({
  label,
  options,
  selected,
  onSelect,
}: {
  label: string;
  options: Record<T, string>;
  selected: T | null;
  onSelect: (option: T) => void;
}) {
  const name = useId();
  return (
    <fieldset className={styles.group}>
      <legend className="visually-hidden">{label}</legend>
      {(Object.keys(options) as T[]).map((option) => (
        <label key={option} className={styles.row}>
          <input
            type="radio"
            name={name}
            className={styles.box}
            checked={option === selected}
            onChange={() => onSelect(option)}
          />
          {options[option]}
        </label>
      ))}
    </fieldset>
  );
}
