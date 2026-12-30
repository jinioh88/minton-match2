import styles from "./Spinner.module.css";

export function Spinner({ label = "불러오는 중" }: { label?: string }) {
  return <span role="progressbar" aria-label={label} className={styles.spinner} />;
}

/** 화면이나 창의 내용을 불러오는 동안 보여준다. */
export function Loading() {
  return (
    <div className={styles.loading}>
      <Spinner />
    </div>
  );
}
