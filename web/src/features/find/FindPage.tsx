"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import { AppButton, AppButtonLink } from "@/components/AppButton";
import { AppChipLink } from "@/components/AppChip";
import { EmptyState } from "@/components/EmptyState";
import { MoreLoader } from "@/components/MoreLoader";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { useSession, viewerOf } from "@/features/auth/session";
import { useMeetupList } from "@/features/meetup/list";
import { toCard } from "@/features/meetup/meetup";
import { MeetupCard } from "@/features/meetup/MeetupCard";
import type { AreaGroup } from "@/features/profile/fields";
import { useReference } from "@/features/profile/use-reference";
import { clearLayers } from "@/lib/history-layers";
import { koreaDay } from "@/lib/korea-time";
import { withFrom } from "@/lib/safe-path";
import { FilterBar } from "./FilterBar";
import { type Filter, filterPath, isFiltered, listPath, NO_FILTER, parseFilter } from "./filter";
import styles from "./find.module.css";

const FORM = "/meetups/new";

/** 모임 열기로 가는 주소. 회원이 아니면 바로 가입으로 보내고, 마치면 모임 열기로 온다. */
function useFormPath(): string {
  const { status } = useSession().session;
  if (status === "guest") return withFrom("/login", FORM);
  if (status === "profileRequired") return withFrom("/signup/profile", FORM);
  return FORM;
}

/** 로그인했는지 알기 전에 누르면 알게 된 뒤에 맞는 곳으로 간다. */
function OpenMeetupLink({ href }: { href: string }) {
  const router = useRouter();
  const loading = useSession().session.status === "loading";
  const [waiting, setWaiting] = useState(false);

  useEffect(() => {
    if (waiting && !loading) router.push(href);
  }, [waiting, loading, href, router]);

  return (
    <AppChipLink
      href={href}
      onClick={(event) => {
        if (!loading) return;
        event.preventDefault();
        setWaiting(true);
      }}
    >
      모임 열기
    </AppChipLink>
  );
}

/** 모임 찾기(A01). 조건은 주소에 있다. */
export function FindPage() {
  const params = useSearchParams();
  const { session } = useSession();
  const areas = useReference<AreaGroup[]>("/api/areas");
  const formPath = useFormPath();
  const today = koreaDay();
  const viewer = viewerOf(session);
  const myLevel = session.status === "member" ? session.profile.skillLevel : null;

  const filter = parseFilter(new URLSearchParams(params), {
    today,
    isMember: myLevel !== null,
    knownAreas:
      areas.data && new Set(areas.data.flatMap(({ areas }) => areas.map(({ code }) => code))),
  });
  // 주소의 동네가 고를 수 있는 곳인지 알기 전에는 읽지 않는다.
  const ready = filter.areas.length === 0 || areas.data !== undefined || areas.error !== undefined;
  const { pages, reload, loadMore } = useMeetupList(viewer, ready ? listPath(filter) : null);

  const change = async (next: Filter) => {
    // 조건을 고르는 창이 더해 둔 방문 기록을 먼저 없애야 바꾼 주소가 남는다.
    await clearLayers();
    window.history.replaceState(null, "", filterPath(next));
    window.scrollTo(0, 0);
  };

  return (
    <PageLayout title="모임 찾기" action={<OpenMeetupLink href={formPath} />}>
      <FilterBar
        filter={filter}
        onChange={change}
        today={today}
        viewer={viewer}
        myLevel={myLevel}
        areas={areas.data ?? []}
      />
      {pages?.error ? (
        <LoadError message={pages.error} onRetry={() => reload()} />
      ) : !pages || (pages.loading && pages.items.length === 0) ? (
        <Loading />
      ) : pages.items.length === 0 && pages.cursor === null ? (
        <Empty
          filtered={isFiltered(filter)}
          formPath={formPath}
          onClear={() => change(NO_FILTER)}
        />
      ) : (
        <>
          <ul className={styles.list}>
            {pages.items.map((item) => (
              <li key={item.meetupId}>
                <MeetupCard card={toCard(item)} href={`/m/${item.meetupId}`} />
              </li>
            ))}
          </ul>
          {pages.cursor !== null && (
            <div className={styles.more}>
              <MoreLoader
                count={pages.items.length}
                error={pages.moreError}
                onMore={loadMore}
              />
            </div>
          )}
        </>
      )}
    </PageLayout>
  );
}

function Empty({
  filtered,
  formPath,
  onClear,
}: {
  filtered: boolean;
  formPath: string;
  onClear: () => void;
}) {
  return filtered ? (
    <EmptyState
      title="조건에 맞는 모임이 아직 없어요"
      message="조건을 넓히거나, 직접 모임을 열어 사람을 모을 수 있어요."
    >
      <AppButtonLink href={formPath}>모임 열기</AppButtonLink>
      <AppButton kind="secondary" onClick={onClear}>
        조건 모두 지우기
      </AppButton>
    </EmptyState>
  ) : (
    <EmptyState
      title="아직 열린 모임이 없어요"
      message="첫 모임을 열어 함께 칠 사람을 모아 보세요."
    >
      <AppButtonLink href={formPath}>모임 열기</AppButtonLink>
    </EmptyState>
  );
}
