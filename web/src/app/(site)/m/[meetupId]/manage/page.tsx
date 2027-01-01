import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ManagePage } from "@/features/meetup/ManagePage";
import { isId } from "@/server/handler";

export const metadata: Metadata = { title: "모임 관리" };

export default async function Page({ params }: { params: Promise<{ meetupId: string }> }) {
  const { meetupId } = await params;
  if (!isId(meetupId)) notFound();
  return <ManagePage id={meetupId} />;
}
