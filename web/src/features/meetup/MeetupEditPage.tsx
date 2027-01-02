"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmSheet, NoticeSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { useToast } from "@/components/AppToast";
import { EmptyState } from "@/components/EmptyState";
import { LoadError, PageLayout } from "@/components/PageLayout";
import { Loading } from "@/components/Spinner";
import { MemberGate } from "@/features/auth/MemberGate";
import { useSession, viewerOf } from "@/features/auth/session";
import type { Area, Profile } from "@/features/profile/profile";
import { ApiError, errorMessage, request } from "@/lib/api-client";
import { clearDraft, loadDraft, saveDraft } from "@/lib/drafts";
import { returnTo } from "@/lib/navigation";
import { useResource } from "@/lib/use-resource";
import type { MeetupDraft } from "./draft";
import { changedOf, confirmationOf, draftOf, editBlockedReason, isSame, joinedOf, resume, updateOf } from "./edit";
import { dropMeetupLists } from "./list";
import { type MeetupResponse, toMemberMeetup } from "./meetup";
import { MeetupForm } from "./MeetupForm";

const TITLE = "모집 글 수정";
const CHANGED = "MEETUP_VERSION_MISMATCH";
/** 그사이 고칠 수 없게 됐다. */
const REFUSED = ["MEETUP_ALREADY_STARTED", "MEETUP_CANCELED", "MEETUP_NOT_FOUND", "NOT_HOST"];

/** 모집 글 수정. 모임 열기와 같은 세 단계에 지금 글의 내용을 채운다. */
export function MeetupEditPage({ id }: { id: string }) {
  return (
    <MemberGate title={TITLE} from={`/m/${id}/edit`}>
      {(profile) => <Loader key={profile.memberId} id={id} me={profile} />}
    </MemberGate>
  );
}

function Loader({ id, me }: { id: string; me: Profile }) {
  const router = useRouter();
  const { session } = useSession();
  const { data, error, retry } = useResource<MeetupResponse>(
    viewerOf(session),
    `/api/meetups/${id}`,
  );
  const hosting = data !== undefined && toMemberMeetup(data).hosting;
  const blocked = data && editBlockedReason(data, hosting);

  if (data && blocked === null) return <Editor id={id} me={me} latest={data} reload={retry} />;

  const back = () => void returnTo(router, hosting ? `/m/${id}/manage` : `/m/${id}`);
  return (
    <PageLayout
      title={TITLE}
      onBack={back}
      footer={
        blocked && <AppButton onClick={back}>{hosting ? "모임 관리" : "모집 글 보기"}</AppButton>
      }
    >
      {blocked ? (
        <EmptyState title="수정할 수 없어요" message={blocked} />
      ) : error ? (
        <LoadError message={errorMessage(error)} onRetry={retry} />
      ) : (
        <Loading />
      )}
    </PageLayout>
  );
}

/** 이 탭에 남긴 것. 그사이 글이 바뀌었으면 이어서 고치지 않는다. */
type Saved = { version: number | undefined; draft: MeetupDraft };

function Editor({
  id,
  me,
  latest,
  reload,
}: {
  id: string;
  me: Profile;
  /** 다른 탭에 다녀오면 새로 읽은 것으로 바뀐다. 사람 수에만 쓴다. */
  latest: MeetupResponse;
  /** 지금 글을 다시 읽어 처음부터 채운다. */
  reload: () => void;
}) {
  const router = useRouter();
  const showToast = useToast();
  const name = `edit:${id}`;
  const [meetup] = useState(latest);
  const [original] = useState(() => draftOf(meetup));
  const [saved] = useState(() => loadDraft<Saved>(name, me.memberId));
  const outdated = saved !== null && saved.version !== meetup.version;
  const [notice, setNotice] = useState<"outdated" | "changed" | { refused: string } | null>(
    outdated ? "outdated" : null,
  );
  const [confirming, setConfirming] = useState<{
    title: string;
    message: string;
    answer: (confirmed: boolean) => void;
  } | null>(null);
  const toManage = () => returnTo(router, `/m/${id}/manage`);

  const save = (draft: MeetupDraft | null) => {
    if (!draft) return clearDraft(name);
    const value: Saved = { version: meetup.version, draft };
    saveDraft(name, me.memberId, value, [`/m/${id}/edit`]);
  };

  const beforeSubmit = async (draft: MeetupDraft, area: Area) => {
    if (!updateOf(draft, area, original)) return "바꾼 내용이 없어요";
    const confirmation = confirmationOf(
      changedOf(draft, area, original),
      latest.pendingApplicationCount ?? 0,
      latest.slots.reduce((total, { capacity, seatsLeft }) => total + capacity - seatsLeft, 0),
    );
    if (!confirmation) return null;
    const confirmed = await new Promise<boolean>((answer) =>
      setConfirming({ ...confirmation, answer }),
    );
    setConfirming(null);
    return confirmed ? null : false;
  };

  const submit = async (draft: MeetupDraft, area: Area, finish: () => void) => {
    try {
      await request("PATCH", `/api/meetups/${id}`, {
        version: meetup.version,
        ...updateOf(draft, area, original),
      });
    } catch (error) {
      if (!(error instanceof ApiError)) throw error;
      if (error.code === CHANGED) setNotice("changed");
      else if (REFUSED.includes(error.code)) setNotice({ refused: error.message });
      else throw error;
      // 알리는 동안 새로 고쳐도 저장할 수 없는 내용이 되살아나지 않게 한다.
      finish();
      dropMeetupLists();
      return false;
    }
    finish();
    dropMeetupLists();
    showToast("모집 글을 수정했어요");
    // 공유 페이지로 돌아가도 고치기 전의 내용이 보이지 않게 한다.
    await returnTo(router, `/m/${id}/manage`, { changed: true });
    return true;
  };

  const refused = typeof notice === "object" && notice !== null ? notice.refused : null;
  return (
    <MeetupForm
      me={me}
      title={TITLE}
      submitLabel="수정하기"
      leaving={{ title: "수정을 그만둘까요?", message: "바꾼 내용이 저장되지 않아요." }}
      notice={
        meetup.status === "OPEN"
          ? undefined
          : "모집을 마감한 글이에요. 고쳐도 다시 모집하지는 않아요"
      }
      initial={saved && !outdated ? resume(saved.draft, original) : original}
      joined={joinedOf(meetup)}
      isUntouched={(draft) => isSame(draft, original)}
      save={save}
      onLeave={toManage}
      beforeSubmit={beforeSubmit}
      onSubmit={submit}
    >
      <ConfirmSheet
        open={confirming !== null}
        onClose={() => confirming?.answer(false)}
        title={confirming?.title ?? ""}
        confirmLabel="수정하기"
        kind="primary"
        onConfirm={() => confirming?.answer(true)}
      >
        <p>{confirming?.message}</p>
      </ConfirmSheet>
      <NoticeSheet
        open={notice === "outdated" || notice === "changed"}
        onClose={() => {
          setNotice(null);
          // 이어서 고치려던 때는 이미 지금 글로 채워져 있다.
          if (notice === "changed") reload();
        }}
        title="그사이 글이 바뀌었어요"
      >
        <p>지금 글을 다시 불러올게요. 고치던 내용은 저장되지 않아요</p>
      </NoticeSheet>
      <NoticeSheet
        open={refused !== null}
        onClose={() => void toManage()}
        title="수정하지 못했어요"
      >
        <p>{refused}</p>
      </NoticeSheet>
    </MeetupForm>
  );
}
