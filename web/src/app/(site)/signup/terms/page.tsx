import type { Metadata } from "next";
import { TermsPage } from "@/features/auth/TermsPage";
import { safePath } from "@/lib/safe-path";
import { config } from "@/server/config";

export const metadata: Metadata = { title: "약관 동의" };

export default async function Page({ searchParams }: PageProps<"/signup/terms">) {
  const { termsUrl, privacyUrl } = config();
  return (
    <TermsPage
      from={safePath((await searchParams).from)}
      termsUrl={termsUrl}
      privacyUrl={privacyUrl}
    />
  );
}
