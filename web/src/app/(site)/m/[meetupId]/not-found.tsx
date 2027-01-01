import { EmptyState } from "@/components/EmptyState";
import { PageLayout } from "@/components/PageLayout";
import { OtherMeetups } from "@/features/meetup/MeetupPage";

export default function MeetupNotFound() {
  return (
    <PageLayout title="모집 글" footer={<OtherMeetups />}>
      <EmptyState title="모임을 찾을 수 없어요" message="주소가 잘못됐거나 없어진 모임이에요." />
    </PageLayout>
  );
}
