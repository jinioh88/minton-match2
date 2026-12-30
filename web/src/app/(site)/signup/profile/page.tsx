import type { Metadata } from "next";
import { ProfileSetupPage } from "@/features/profile/ProfileSetupPage";
import { safePath } from "@/lib/safe-path";

export const metadata: Metadata = { title: "프로필 만들기" };

export default async function Page({ searchParams }: PageProps<"/signup/profile">) {
  return <ProfileSetupPage from={safePath((await searchParams).from)} />;
}
