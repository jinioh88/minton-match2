"use client";

import { useSearchParams } from "next/navigation";
import { useEffect } from "react";
import { AppButtonLink } from "@/components/AppButton";
import { AppChip, AppChipLink, ChipRow } from "@/components/AppChip";
import { AppTag } from "@/components/AppTag";
import { EmptyState } from "@/components/EmptyState";
import { MoreLoader } from "@/components/MoreLoader";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { MemberGate } from "@/features/auth/MemberGate";
import { useSession, viewerOf } from "@/features/auth/session";
import { dropMeetupLists, useMyMeetupList } from "@/features/meetup/list";
import { changeNote, changesOf, toCard } from "@/features/meetup/meetup";
import { MeetupCard } from "@/features/meetup/MeetupCard";
import { type MyMeetup, myMeetupTag } from "@/features/meetup/participation";
import styles from "./my-meetups.module.css";

const PATH = "/my-meetups";
const WHEN = [
  { label: "예정", past: false },
  { label: "지난", past: true },
];

/** 내 모임(A10). 신청하거나 참가하거나 연 모임을 함께 본다. */
export function MyMeetupsPage() {
  return (
    <MemberGate title="내 모임" from={PATH}>
      {() => <MyMeetups />}
    </MemberGate>
  );
}

function MyMeetups() {
  const { session } = useSession();
  // 상세에서 뒤로 와도 보던 쪽이 나오도록 주소에 둔다.
  const past = useSearchParams().get("when") === "past";
  const { pages, reload, loadMore } = useMyMeetupList(
    viewerOf(session),
    `/api/members/me/meetups?when=${past ? "PAST" : "UPCOMING"}`,
  );

  useEffect(() => {
    // 알림이 없어 결과를 여기서 확인하므로, 돌아오면 새로 읽는다.
    const onVisible = () => {
      if (document.visibilityState === "visible") reload(true);
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, [reload]);

  return (
    <PageLayout
      title="내 모임"
      action={<AppChipLink href="/meetups/new">모임 열기</AppChipLink>}
    >
      <ChipRow label="시기">
        {WHEN.map((item) => (
          <AppChip
            key={item.label}
            selected={item.past === past}
            onClick={() =>
              window.history.replaceState(null, "", item.past ? `${PATH}?when=past` : PATH)
            }
          >
            {item.label}
          </AppChip>
        ))}
      </ChipRow>
      <div className={styles.content}>
        {pages?.error ? (
          <LoadError message={pages.error} onRetry={() => reload()} />
        ) : !pages || (pages.loading && pages.items.length === 0) ? (
          <Loading />
        ) : pages.items.length === 0 && pages.cursor === null ? (
          <Empty past={past} />
        ) : (
          <>
            <ul className={styles.list}>
              {pages.items.map((item) => (
                <li key={item.meetup.meetupId}>
                  <Item item={item} />
                </li>
              ))}
            </ul>
            {pages.cursor !== null && (
              <MoreLoader count={pages.items.length} error={pages.moreError} onMore={loadMore} />
            )}
          </>
        )}
      </div>
    </PageLayout>
  );
}

function Item({ item }: { item: MyMeetup }) {
  const { meetupId } = item.meetup;
  const tag = myMeetupTag(item);
  return (
    <MeetupCard
      card={toCard(item.meetup)}
      href={item.roles.includes("HOST") ? `/m/${meetupId}/manage` : `/m/${meetupId}`}
      tag={<AppTag kind={tag.kind}>{tag.label}</AppTag>}
      note={changeNote(changesOf(item, item.meetup))}
    />
  );
}

function Empty({ past }: { past: boolean }) {
  return past ? (
    <EmptyState title="지난 모임이 없어요" message="끝난 모임이 여기에 모여요." />
  ) : (
    <EmptyState title="예정된 모임이 없어요" message="모임을 찾아 신청하거나 직접 열어 보세요.">
      <AppButtonLink href="/" onClick={dropMeetupLists}>
        모임 찾아보기
      </AppButtonLink>
      <AppButtonLink href="/meetups/new" kind="secondary">
        모임 열기
      </AppButtonLink>
    </EmptyState>
  );
}
