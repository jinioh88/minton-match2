import type { Metadata } from "next";
import { MePage } from "@/features/profile/MePage";

export const metadata: Metadata = { title: "내 정보" };

export default function Page() {
  return <MePage />;
}
