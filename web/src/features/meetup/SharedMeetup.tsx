import { AppButton } from "@/components/AppButton";
import { PageLayout } from "@/components/PageLayout";
import { levelLabel } from "@/features/profile/profile";
import { GradeLine } from "./GradeLine";
import type { PublicMeetup } from "./meetup";
import styles from "./meetup.module.css";
import { SlotRow } from "./SlotRow";

/** 신청(S07)이 생기면 `OPEN`일 때의 동작을 넣는다. */
const BLOCKED_REASONS: Record<PublicMeetup["status"], string> = {
  OPEN: "신청은 준비 중이에요",
  CLOSED: "모집이 끝났어요",
  CANCELED: "취소된 모임에는 신청할 수 없어요",
};

/** 신청할 수 없는 글은 맨 위에 상태를 먼저 보여준다. */
const ENDED_TITLES = { CLOSED: "모집이 끝났어요", CANCELED: "취소된 모임이에요" };

/** 모집 글 공유 페이지(W01). */
export function SharedMeetup({ meetup }: { meetup: PublicMeetup }) {
  const { status, period, location, conditions, composition, slots, description } = meetup;
  const canceled = status === "CANCELED";
  const endedTitle = status === "OPEN" ? null : ENDED_TITLES[status];
  const people = composition.reduce((total, { count }) => total + count, 0);

  return (
    <PageLayout
      title="모집 글"
      footer={<AppButton disabledReason={BLOCKED_REASONS[status]}>신청하기</AppButton>}
    >
      <div className={styles.stack}>
        <div className={styles.group}>
          {endedTitle && <h2 className={styles.display}>{endedTitle}</h2>}
          {endedTitle ? (
            <p className={styles.cardTitle}>{period}</p>
          ) : (
            <h2 className={styles.display}>{period}</h2>
          )}
          <p>{location}</p>
          <p className={styles.note}>{conditions}</p>
        </div>
        {!canceled && (
          <>
            <section className={styles.group}>
              <h3 className={styles.section}>지금 모인 사람 {people}명</h3>
              <GradeLine composition={composition} slots={slots} />
              {/* 바로 위의 급수 줄이 같은 내용을 읽어 준다. */}
              <p aria-hidden>
                {composition.map(({ level, count }) => `${levelLabel(level)} ${count}명`).join(" · ")}
              </p>
            </section>
            <section className={styles.group}>
              <h3 className={styles.section}>남은 자리</h3>
              <ul className={styles.slots}>
                {slots.map((slot) => (
                  <SlotRow key={slot.label} slot={slot} />
                ))}
              </ul>
            </section>
            <section className={styles.group}>
              <h3 className={styles.section}>주최자의 한마디</h3>
              <p className={styles.description}>{description || "남긴 말이 없어요"}</p>
            </section>
          </>
        )}
      </div>
    </PageLayout>
  );
}
