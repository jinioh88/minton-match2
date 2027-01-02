"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { AppBottomSheet } from "@/components/AppBottomSheet";
import { AppButton } from "@/components/AppButton";
import { useToast } from "@/components/AppToast";
import { MemberGate } from "@/features/auth/MemberGate";
import type { Area, Profile } from "@/features/profile/profile";
import { ApiError, request } from "@/lib/api-client";
import { clearDraft, loadDraft, saveDraft } from "@/lib/drafts";
import { clearLayers } from "@/lib/history-layers";
import { canGoBack } from "@/lib/navigation";
import { emptyDraft, isEmpty, type MeetupDraft, toRequest } from "./draft";
import { dropMeetupLists } from "./list";
import { MeetupForm } from "./MeetupForm";

const PATH = "/meetups/new";
const DRAFT = "meetup";

/** 모임 열기(A08). */
export function MeetupFormPage() {
  return (
    <MemberGate title="모임 열기" from={PATH}>
      {/* 다른 회원으로 바뀌면 앞사람이 적던 내용을 버리고 새로 시작한다. */}
      {(profile) => <NewMeetup key={profile.memberId} me={profile} />}
    </MemberGate>
  );
}

function NewMeetup({ me }: { me: Profile }) {
  const router = useRouter();
  const showToast = useToast();
  const [initial] = useState(() => loadDraft<MeetupDraft>(DRAFT, me.memberId) ?? emptyDraft());
  const [existing, setExisting] = useState<number | null>(null);

  const save = (draft: MeetupDraft | null) => {
    if (draft) saveDraft(DRAFT, me.memberId, draft, [PATH]);
    else clearDraft(DRAFT);
  };

  const open = async (id: number, created: boolean) => {
    clearDraft(DRAFT);
    dropMeetupLists();
    if (created) showToast("모임을 열었어요");
    await clearLayers();
    router.replace(`/m/${id}`);
  };

  const submit = async (draft: MeetupDraft, area: Area, finish: () => void) => {
    const body = toRequest(draft, area);
    let id: number;
    try {
      id = (await request<{ meetupId: number }>("POST", "/api/meetups", body)).meetupId;
    } catch (error) {
      if (!(error instanceof ApiError && error.code === "MEETUP_DUPLICATED" && error.meetupId)) {
        throw error;
      }
      // 앞서 답을 받지 못한 것이 올라가 있었으면 바로 연다.
      if (draft.unconfirmed !== JSON.stringify(body)) {
        setExisting(error.meetupId);
        return false;
      }
      id = error.meetupId;
    }
    finish();
    await open(id, true);
    return true;
  };

  return (
    <MeetupForm
      me={me}
      title="모임 열기"
      submitLabel="모집 시작하기"
      leaving={{ title: "모임 열기를 그만둘까요?", message: "적은 내용이 사라져요." }}
      initial={initial}
      joined={[{ skillLevel: me.skillLevel, count: 1 }]}
      isUntouched={isEmpty}
      save={save}
      onLeave={() => (canGoBack() ? router.back() : router.replace("/"))}
      onSubmit={submit}
    >
      <AppBottomSheet
        open={existing !== null}
        onClose={() => setExisting(null)}
        title="이미 연 모임이 있어요"
        footer={
          <AppButton onClick={() => existing !== null && void open(existing, false)}>
            모임 보기
          </AppButton>
        }
      >
        <p>
          같은 시각, 같은 장소에 연 모임이 이미 있어요. 그 모임을 보여 드릴게요. 지금 적은 내용은
          저장되지 않아요.
        </p>
      </AppBottomSheet>
    </MeetupForm>
  );
}
