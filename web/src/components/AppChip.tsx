import Link from "next/link";
import styles from "./AppChip.module.css";

type Props = {
  children: string;
  /** 고르는 칩이 아니라 누르는 버튼이면 없다. */
  selected?: boolean;
  /** 같은 글자의 칩이 여럿일 때 낭독기가 읽는 이름. */
  label?: string;
  onClick: () => void;
  /** 누르면 고르는 창이 열린다. */
  opensSheet?: boolean;
};

export function AppChip({ children, selected, label, onClick, opensSheet }: Props) {
  return (
    <button
      type="button"
      className={styles.chip}
      aria-pressed={selected}
      aria-label={label}
      aria-haspopup={opensSheet ? "dialog" : undefined}
      onClick={onClick}
    >
      {children}
      {opensSheet && (
        <svg viewBox="0 0 24 24" aria-hidden>
          <path d="M6 9l6 6 6-6" />
        </svg>
      )}
    </button>
  );
}

/** 칩 모양의 링크. */
export function AppChipLink({
  href,
  onClick,
  children,
}: {
  href: string;
  onClick?: React.MouseEventHandler;
  children: string;
}) {
  return (
    <Link href={href} onClick={onClick} className={styles.chip}>
      {children}
    </Link>
  );
}

/** 넘치면 옆으로 미는 한 줄. */
export function ChipRow({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div role="group" aria-label={label} className={styles.row}>
      {children}
    </div>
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
