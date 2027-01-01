import styles from "./EmptyState.module.css";

/** 보여줄 것이 없을 때 상황, 이유, 할 수 있는 일을 함께 보여준다. */
export function EmptyState({
  title,
  message,
  children,
}: {
  title: string;
  message: string;
  children?: React.ReactNode;
}) {
  return (
    <div className={styles.empty}>
      <h2 className={styles.title}>{title}</h2>
      <p className={styles.message}>{message}</p>
      {children && <div className={styles.actions}>{children}</div>}
    </div>
  );
}
