import type { Metadata } from "next";
import { MemberComingSoon } from "@/features/shell/ComingSoon";

export const metadata: Metadata = { title: "채팅" };

export default function ChatPage() {
  return <MemberComingSoon title="채팅" from="/chat" />;
}
