"use client";

import { PageLayout } from "@/components/PageLayout";
import { MemberGate } from "@/features/auth/MemberGate";

/** 아직 만들지 않은 탭. */
export function ComingSoon({ title }: { title: string }) {
  return (
    <PageLayout title={title}>
      <p>준비하고 있어요</p>
    </PageLayout>
  );
}

export function MemberComingSoon({ title, from }: { title: string; from: string }) {
  return (
    <MemberGate title={title} from={from}>
      {() => <ComingSoon title={title} />}
    </MemberGate>
  );
}
