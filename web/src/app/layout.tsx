import type { Metadata } from "next";
import "pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css";
import "../../../shared/design-tokens/dist/tokens.css";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "민턴트립", template: "%s | 민턴트립" },
  description: "배드민턴 매칭 서비스",
  // 검색에 나올 화면만 각자 연다.
  robots: { index: false, follow: false },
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
