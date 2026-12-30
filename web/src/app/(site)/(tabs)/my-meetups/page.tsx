import type { Metadata } from "next";
import { MemberComingSoon } from "@/features/shell/ComingSoon";

export const metadata: Metadata = { title: "내 모임" };

export default function MyMeetupsPage() {
  return <MemberComingSoon title="내 모임" from="/my-meetups" />;
}
