import { GradeBadge } from "@/components/GradeBadge";
import { gradeOf, levelLabel } from "@/features/profile/profile";
import type { LevelCount, Slot } from "./meetup";
import styles from "./meetup.module.css";

/** 하나씩 그리는 한도. 넘으면 급수별로 묶는다. 앱과 같다. */
const MAX_SINGLES = 14;

const sum = (counts: number[]) => counts.reduce((total, count) => total + count, 0);

/** 모인 사람과 빈자리. 높은 급수부터 놓고 내 자리만 노란색이다. 낭독기에는 하나로 읽힌다. */
export function GradeLine({ composition, slots }: { composition: LevelCount[]; slots: Slot[] }) {
  const vacancies = sum(slots.map(({ seatsLeft }) => seatsLeft));
  const grouped = sum(composition.map(({ count }) => count)) + vacancies > MAX_SINGLES;
  const label = [
    ...composition.map(({ level, count }) => `${levelLabel(level)} ${count}명`),
    ...(vacancies > 0 ? [`빈자리 ${vacancies}개`] : []),
  ].join(", ");

  const repeat = (key: string, count: number, badge: React.ReactNode) => {
    if (count === 0) return null;
    if (grouped) {
      return (
        <span key={key} className={styles.counted}>
          {badge}×{count}
        </span>
      );
    }
    return Array.from({ length: count }, (_, index) => <span key={`${key}-${index}`}>{badge}</span>);
  };

  return (
    <div role="img" aria-label={label}>
      <div className={styles.line} aria-hidden>
        {composition.map(({ level, count }) =>
          repeat(level, count, <GradeBadge grade={gradeOf(level)} />),
        )}
        {slots.map(({ label, seatsLeft, forMe }) =>
          repeat(
            label,
            seatsLeft,
            <span className={`${styles.vacancy} ${forMe ? styles.myVacancy : ""}`}>+</span>,
          ),
        )}
      </div>
    </div>
  );
}
