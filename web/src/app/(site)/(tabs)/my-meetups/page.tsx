import type { Metadata } from "next";
import { Suspense } from "react";
import { PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { MyMeetupsPage } from "@/features/my-meetups/MyMeetupsPage";

export const metadata: Metadata = { title: "내 모임" };

export default function Page() {
  return (
    <Suspense
      fallback={
        <PageLayout title="내 모임">
          <Loading />
        </PageLayout>
      }
    >
      <MyMeetupsPage />
    </Suspense>
  );
}
