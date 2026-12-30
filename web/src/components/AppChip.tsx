import styles from "./AppChip.module.css";

type Props = { children: string; selected: boolean; onClick: () => void };

export function AppChip({ children, selected, onClick }: Props) {
  return (
    <button type="button" className={styles.chip} aria-pressed={selected} onClick={onClick}>
      {children}
    </button>
  );
}

/** 칩을 묶는다. 이름표가 화면 낭독기에도 묶음의 이름으로 읽힌다. */
export function ChipGroup({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{label}</legend>
      <div className={styles.chips}>{children}</div>
    </fieldset>
  );
}
