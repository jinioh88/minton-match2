import type { Metadata } from "next";
import { Suspense } from "react";
import { PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { FindPage } from "@/features/find/FindPage";
import { config } from "@/server/config";

export const metadata: Metadata = {
  robots: { index: true, follow: true },
  // 조건이 붙은 주소는 검색 결과에 따로 나오지 않게 한다.
  alternates: { canonical: config().siteUrl },
};

export default function Page() {
  return (
    <Suspense
      fallback={
        <PageLayout title="모임 찾기">
          <Loading />
        </PageLayout>
      }
    >
      <FindPage />
    </Suspense>
  );
}
