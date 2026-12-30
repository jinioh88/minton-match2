import type { Slot } from "./meetup";
import styles from "./meetup.module.css";

/** 급수 구간과 남은 자리. */
export function SlotRow({ slot }: { slot: Slot }) {
  return (
    <li className={styles.slot}>
      <span>
        <strong className={styles.section}>{slot.label}</strong>{" "}
        <span className={styles.note}>{slot.capacity}명 모집</span>
      </span>{" "}
      <strong className={styles.section}>
        {slot.seatsLeft > 0 ? `${slot.seatsLeft}자리` : "마감"}
      </strong>
    </li>
  );
}
