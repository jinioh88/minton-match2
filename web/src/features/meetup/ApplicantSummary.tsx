import { AppTag } from "@/components/AppTag";
import { GradeBadge } from "@/components/GradeBadge";
import { GENDERS, gradeOf, levelLabel } from "@/features/profile/profile";
import styles from "./manage.module.css";
import meetupStyles from "./meetup.module.css";
import type { Applicant } from "./participation";

/** 신청자의 급수와 참여, 노쇼, 함께 친 횟수. 노쇼가 있어도 색으로 강조하지 않는다. */
export function ApplicantSummary({ applicant }: { applicant: Applicant }) {
  const { currentSkillLevel: level, nickname, gender, stats } = applicant;
  const counts = [
    { label: "참여", count: stats.participationCount },
    { label: "노쇼", count: stats.noShowCount },
    { label: "나와 함께", count: stats.playedTogetherCount },
  ];
  return (
    <div className={meetupStyles.group}>
      <div className={styles.who}>
        <GradeBadge grade={gradeOf(level)} />
        <h2 className={meetupStyles.display}>{nickname}</h2>
      </div>
      <p className={meetupStyles.note}>
        {levelLabel(level)} (자가 신고) · {GENDERS[gender]}
      </p>
      <dl className={styles.counts}>
        {counts.map(({ label, count }) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>
              {count}
              <span className="visually-hidden">회</span>
            </dd>
          </div>
        ))}
      </dl>
      {stats.firstTime && (
        <p>
          <AppTag>첫 참여</AppTag>
        </p>
      )}
    </div>
  );
}
