import type { Metadata } from "next";
import { TermsPage } from "@/features/auth/TermsPage";
import { safePath } from "@/lib/safe-path";

export const metadata: Metadata = { title: "약관 동의" };

export default async function Page({ searchParams }: PageProps<"/signup/terms">) {
  return <TermsPage from={safePath((await searchParams).from)} />;
}
