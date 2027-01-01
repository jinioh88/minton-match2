"use client";

import { useTransition } from "react";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";

export default function MeetupError({ retry }: { retry: () => void }) {
  const [loading, startTransition] = useTransition();
  return (
    <PageLayout title="모집 글">
      {loading ? (
        <Loading />
      ) : (
        <LoadError
          message="모임을 불러오지 못했어요. 잠시 후 다시 시도해 주세요"
          onRetry={() => startTransition(retry)}
        />
      )}
    </PageLayout>
  );
}
