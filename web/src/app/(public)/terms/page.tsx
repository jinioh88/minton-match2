import type { Metadata } from "next";
import { LegalDocument } from "@/features/legal/LegalDocument";
import { legalDocument } from "@/server/legal";

export const dynamic = "force-static";

const title = "이용약관";

export const metadata: Metadata = { title };

export default function TermsOfServicePage() {
  return <LegalDocument title={title} {...legalDocument("terms-of-service")} />;
}
