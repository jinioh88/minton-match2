import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ApplyPage } from "@/features/meetup/ApplyPage";
import { isId } from "@/server/handler";

export const metadata: Metadata = { title: "신청하기" };

export default async function Page({ params }: { params: Promise<{ meetupId: string }> }) {
  const { meetupId } = await params;
  if (!isId(meetupId)) notFound();
  return <ApplyPage id={meetupId} />;
}
