import type { Metadata } from "next";
import "pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css";
import "../../../shared/design-tokens/dist/tokens.css";
import "./globals.css";

export const metadata: Metadata = {
  title: "minton-match",
  description: "배드민턴 매칭 서비스",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="ko">
      <body>{children}</body>
    </html>
  );
}
