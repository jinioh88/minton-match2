import type { Metadata } from "next";
import { ComingSoon } from "@/features/shell/ComingSoon";

export const metadata: Metadata = { robots: { index: true, follow: true } };

export default function FindPage() {
  return <ComingSoon title="모임 찾기" />;
}
