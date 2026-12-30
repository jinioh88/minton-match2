import type { Metadata } from "next";
import { ProfileEditPage } from "@/features/profile/ProfileEditPage";

export const metadata: Metadata = { title: "프로필 수정" };

export default function Page() {
  return <ProfileEditPage />;
}
