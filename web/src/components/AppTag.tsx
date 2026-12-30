import styles from "./AppTag.module.css";

type Props = { children: string; kind?: "basic" | "mine" | "done" | "negative" };

/** 상태를 한두 단어로 적는다. 노란색인 `mine`은 내 자리에만 쓴다. */
export function AppTag({ children, kind = "basic" }: Props) {
  return <span className={`${styles.tag} ${styles[kind]}`}>{children}</span>;
}
