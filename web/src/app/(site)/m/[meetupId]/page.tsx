import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { previewOf } from "@/features/meetup/meetup";
import { MeetupPage } from "@/features/meetup/MeetupPage";
import { config } from "@/server/config";
import { getPublicMeetup } from "@/server/meetup";

type Props = { params: Promise<{ meetupId: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { meetupId } = await params;
  const result = await getPublicMeetup(meetupId);
  if (result.kind === "notFound") return { title: "모임을 찾을 수 없어요" };
  if (result.kind === "error") return { title: "모집 글" };
  const { title, description } = previewOf(result.meetup);
  const url = `${config().siteUrl}/m/${meetupId}`;
  return {
    title,
    description,
    alternates: { canonical: url },
    // 마감, 종료, 취소된 글은 검색에서 뺀다. 링크로는 계속 볼 수 있다.
    ...(result.meetup.status === "OPEN" && { robots: { index: true, follow: true } }),
    openGraph: {
      title,
      description,
      url,
      siteName: "민턴트립",
      locale: "ko_KR",
      type: "website",
    },
  };
}

export default async function Page({ params }: Props) {
  const { meetupId } = await params;
  const result = await getPublicMeetup(meetupId);
  if (result.kind === "notFound") notFound();
  // 500으로 답해야 검색 엔진이 글이 없어진 것으로 보지 않는다. 화면은 error.tsx가 그린다.
  if (result.kind === "error") throw new Error("모집 글을 불러오지 못했다");
  return <MeetupPage id={meetupId} meetup={result.meetup} />;
}
