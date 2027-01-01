import type { Metadata } from "next";
import { MeetupFormPage } from "@/features/meetup/MeetupFormPage";

export const metadata: Metadata = { title: "모임 열기" };

export default function Page() {
  return <MeetupFormPage />;
}
