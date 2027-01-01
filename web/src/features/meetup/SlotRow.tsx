import { AppTag } from "@/components/AppTag";
import { type Slot, seatsLabel } from "./meetup";
import styles from "./meetup.module.css";

/** 급수 구간과 남은 자리. `note`는 내 급수인데 갈 수 없는 이유다. */
export function SlotRow({ slot, note }: { slot: Slot; note?: string | null }) {
  return (
    <li className={`${styles.slot} ${slot.forMe ? styles.mySlot : ""}`}>
      <span>
        <strong className={styles.section}>{slot.label}</strong>{" "}
        <span className={styles.note}>{slot.capacity}명 모집</span>
      </span>{" "}
      <span className={styles.seats}>
        {slot.forMe && <AppTag kind="mine">내 급수</AppTag>}{" "}
        <strong className={styles.section}>{seatsLabel(slot)}</strong>
      </span>
      {note && <span className={`${styles.note} ${styles.slotNote}`}>{note}</span>}
    </li>
  );
}
