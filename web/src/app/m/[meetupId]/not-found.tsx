import { AppButtonLink } from "@/components/AppButton";
import { PageLayout } from "@/components/PageLayout";
import styles from "@/features/meetup/meetup.module.css";

export default function MeetupNotFound() {
  return (
    <PageLayout title="모집 글" footer={<AppButtonLink href="/">민턴트립 둘러보기</AppButtonLink>}>
      <div className={styles.group}>
        <h2 className={styles.display}>모임을 찾을 수 없어요</h2>
        <p>주소가 잘못됐거나 없어진 모임이에요.</p>
      </div>
    </PageLayout>
  );
}
