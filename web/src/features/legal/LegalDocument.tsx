import { Fragment } from "react";
import { PageLayout } from "@/components/PageLayout";
import styles from "./legal.module.css";
import type { Block, Inline } from "./markdown";

type Props = {
  title: string;
  /** 공개할 수 없으면 `null`이다. */
  blocks: Block[] | null;
  draft: boolean;
};

/** 약관과 개인정보 처리방침(W07). */
export function LegalDocument({ title, blocks, draft }: Props) {
  return (
    <PageLayout title={title}>
      {blocks === null ? (
        <p>준비하고 있어요</p>
      ) : (
        <div className={styles.document}>
          {draft && (
            <p className={styles.draft}>
              <strong>초안</strong> 아직 시행하지 않아요. 【 】는 정하지 않은 값이에요.
            </p>
          )}
          {blocks.map((block, index) => (
            <BlockView key={index} block={block} title={title} />
          ))}
        </div>
      )}
    </PageLayout>
  );
}

function BlockView({ block, title }: { block: Block; title: string }) {
  switch (block.kind) {
    case "h1":
      return null; // 화면 제목으로 이미 보여준다.
    case "h2":
      return <h2 className={styles.h2}>{text(block.content)}</h2>;
    case "h3":
      return <h3 className={styles.h3}>{text(block.content)}</h3>;
    case "p":
      return <p>{text(block.content)}</p>;
    case "ul":
      return <ul className={styles.list}>{items(block.items)}</ul>;
    case "ol":
      return (
        <ol start={block.start} className={styles.list}>
          {items(block.items)}
        </ol>
      );
    case "table":
      return (
        // 넓은 표는 이 안에서만 옆으로 민다. 키보드로도 밀 수 있어야 한다.
        <div className={styles.scroll} role="region" aria-label={`${title}의 표`} tabIndex={0}>
          <table className={styles.table}>
            <thead>
              <tr>
                {block.head.map((cell, index) => (
                  <th key={index} scope="col">
                    {text(cell)}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {block.rows.map((row, index) => (
                <tr key={index}>
                  {row.map((cell, index) => (
                    <td key={index}>{text(cell)}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      );
  }
}

const items = (list: Inline[][]) => list.map((item, index) => <li key={index}>{text(item)}</li>);

const text = (content: Inline[]) =>
  content.map((part, index) => {
    if (part.kind === "link") {
      return (
        <a key={index} href={part.href}>
          {part.text}
        </a>
      );
    }
    if (part.kind === "text") return <Fragment key={index}>{part.text}</Fragment>;
    return <strong key={index}>{part.text}</strong>;
  });
