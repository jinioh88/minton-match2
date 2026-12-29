import { GradeBadge, type Grade } from "@/components/GradeBadge";
import styles from "./page.module.css";

// 디자인 값이 제대로 적용되는지 보는 임시 화면. 실제 첫 화면이 정해지면 바꾼다.

const COLORS = [
  "brand",
  "brand-strong",
  "brand-deep",
  "brand-subtle",
  "highlight",
  "highlight-subtle",
  "text",
  "text-secondary",
  "text-on-brand",
  "text-on-dark",
  "background",
  "surface",
  "divider",
  "control",
  "danger",
  "danger-subtle",
  "disabled",
  "disabled-text",
  "focus",
  "scrim",
];
const GRADES: Grade[] = ["s", "a", "b", "c", "d", "beginner"];
const FONTS = [
  "display",
  "title",
  "card-title",
  "section",
  "body",
  "button",
  "body-small",
  "caption",
];
const SPACES = ["xs", "sm", "md", "lg", "xl", "xxl", "xxxl"];

export default function Home() {
  return (
    <main className={styles.page}>
      <header>
        <h1 className={styles.title}>디자인 값 확인</h1>
        <p className={styles.note}>개발용 임시 화면이에요.</p>
      </header>

      <section className={styles.section}>
        <h2 className={styles.heading}>색상</h2>
        <ul className={styles.colors}>
          {COLORS.map((name) => (
            <li key={name} className={styles.color}>
              <span
                className={styles.swatch}
                data-token={`--color-${name}`}
                style={{ background: `var(--color-${name})` }}
              />
              {name}
            </li>
          ))}
        </ul>
      </section>

      <section className={styles.section}>
        <h2 className={styles.heading}>급수</h2>
        <ul className={styles.grades}>
          {GRADES.map((grade) => (
            <li key={grade}>
              <GradeBadge grade={grade} />
            </li>
          ))}
        </ul>
      </section>

      <section className={styles.section}>
        <h2 className={styles.heading}>글꼴</h2>
        <ul className={styles.list}>
          {FONTS.map((name) => (
            <li
              key={name}
              data-token={`--font-${name}`}
              style={{ font: `var(--font-${name})` }}
            >
              {name} 은평구 체육관 14:00
            </li>
          ))}
        </ul>
      </section>

      <section className={styles.section}>
        <h2 className={styles.heading}>간격</h2>
        <ul className={styles.list}>
          {SPACES.map((name) => (
            <li key={name} className={styles.space}>
              <span
                className={styles.bar}
                data-token={`--space-${name}`}
                style={{ width: `var(--space-${name})` }}
              />
              {name}
            </li>
          ))}
        </ul>
      </section>
    </main>
  );
}
