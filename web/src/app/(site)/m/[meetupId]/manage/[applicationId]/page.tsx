import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ApplicantPage } from "@/features/meetup/ApplicantPage";
import { isId } from "@/server/handler";

export const metadata: Metadata = { title: "신청자" };

type Props = { params: Promise<{ meetupId: string; applicationId: string }> };

export default async function Page({ params }: Props) {
  const { meetupId, applicationId } = await params;
  if (!isId(meetupId) || !isId(applicationId)) notFound();
  return <ApplicantPage meetupId={meetupId} applicationId={Number(applicationId)} />;
}
