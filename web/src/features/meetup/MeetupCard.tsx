import Link from "next/link";
import { AppTag } from "@/components/AppTag";
import { GradeLine } from "./GradeLine";
import { type Card, seatsLabel } from "./meetup";
import styles from "./meetup.module.css";

/** 모집 글 카드. `href`가 없으면 누를 수 없는 미리보기다. */
export function MeetupCard({
  card,
  href,
  tag = <CardTag card={card} />,
}: {
  card: Card;
  href?: string;
  tag?: React.ReactNode;
}) {
  const content = (
    <>
      <span className={styles.cardHead}>
        <strong className={styles.cardTitle}>{card.period}</strong> {tag}
      </span>
      <span>{card.location}</span>
      <GradeLine composition={card.composition} slots={card.slots} />
      <span className={styles.note}>
        {card.slots.map((slot) => `${slot.label} ${seatsLabel(slot)}`).join(" · ")}
        <br />
        {card.summary}
      </span>
    </>
  );
  return href ? (
    <Link href={href} className={styles.card}>
      {content}
    </Link>
  ) : (
    <div className={styles.card}>{content}</div>
  );
}

/** 하나만 보여준다. 내 자리가 우선이다. */
function CardTag({ card }: { card: Card }) {
  if (card.tag === "forMe") return <AppTag kind="mine">내 급수 자리</AppTag>;
  if (card.tag === "beginner") return <AppTag>초보 환영</AppTag>;
  return null;
}
