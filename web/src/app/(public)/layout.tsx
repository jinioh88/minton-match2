import styles from "@/features/shell/shell.module.css";

/** 누구나 링크로 여는 화면. 로그인 상태를 확인하지 않는다. */
export default function PublicLayout({ children }: { children: React.ReactNode }) {
  return <div className={styles.frame}>{children}</div>;
}
