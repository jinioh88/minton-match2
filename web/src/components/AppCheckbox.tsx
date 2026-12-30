import styles from "./AppCheckbox.module.css";

type Props = {
  children: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
  strong?: boolean;
};

export function AppCheckbox({ children, checked, onChange, strong }: Props) {
  return (
    <label className={`${styles.row} ${strong ? styles.strong : ""}`}>
      <input
        type="checkbox"
        className={styles.box}
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
      />
      {children}
    </label>
  );
}
