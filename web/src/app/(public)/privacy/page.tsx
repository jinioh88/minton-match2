import type { Metadata } from "next";
import { LegalDocument } from "@/features/legal/LegalDocument";
import { legalDocument } from "@/server/legal";

export const dynamic = "force-static";

const title = "개인정보 처리방침";

export const metadata: Metadata = { title };

export default function PrivacyPolicyPage() {
  return <LegalDocument title={title} {...legalDocument("privacy-policy")} />;
}
