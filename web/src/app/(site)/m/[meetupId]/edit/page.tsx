import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { MeetupEditPage } from "@/features/meetup/MeetupEditPage";
import { isId } from "@/server/handler";

export const metadata: Metadata = { title: "모집 글 수정" };

export default async function Page({ params }: { params: Promise<{ meetupId: string }> }) {
  const { meetupId } = await params;
  if (!isId(meetupId)) notFound();
  return <MeetupEditPage id={meetupId} />;
}
