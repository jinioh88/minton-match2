"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { ApiError, errorMessage, onLoggedOut, request } from "@/lib/api-client";
import { clearDraftsWithOtherTabs } from "@/lib/drafts";
import type { Member, Profile } from "@/features/profile/profile";
import { rememberProvider } from "./last-provider";

export type Session =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "guest" }
  | { status: "profileRequired" }
  | { status: "member"; profile: Profile };

type Value = {
  session: Session;
  reload: () => Promise<void>;
  setProfile: (profile: Member) => void;
};

const SessionContext = createContext<Value | null>(null);

export function useSession(): Value {
  const value = useContext(SessionContext);
  if (!value) throw new Error("SessionProvider 안에서만 쓸 수 있다");
  return value;
}

/** 누가 보고 있는지. 이 값이 바뀌면 앞사람에게 보인 내용을 쓰지 않는다. 아직 모르면 `null`이다. */
export function viewerOf(session: Session): string | null {
  switch (session.status) {
    case "loading":
      return null;
    case "member": {
      // 급수나 성별을 바꾸면 갈 수 있는 자리가 달라진다.
      const { memberId, skillLevel, gender } = session.profile;
      return `${memberId}:${skillLevel}:${gender}`;
    }
    default:
      return session.status;
  }
}

const toSession = (member: Member): Session =>
  member.status === "ACTIVE"
    ? { status: "member", profile: member as Profile }
    : { status: "profileRequired" };

/** 로그인 상태. 토큰은 스크립트가 볼 수 없으므로 내 정보를 불러와 확인한다. */
export function SessionProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<Session>({ status: "loading" });

  const reload = useCallback(async () => {
    try {
      const member = await request<Member>("GET", "/api/members/me");
      rememberProvider();
      setSession(toSession(member));
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setSession({ status: "guest" });
        return;
      }
      // 이미 알고 있는 상태는 연결 오류로 지우지 않는다.
      setSession((before) =>
        before.status === "loading" || before.status === "error"
          ? { status: "error", message: errorMessage(error) }
          : before,
      );
    }
  }, []);

  useEffect(() => {
    void reload();
    // 다른 탭에서 로그인하거나 로그아웃했을 수 있다.
    const onVisible = () => {
      if (document.visibilityState === "visible") void reload();
    };
    document.addEventListener("visibilitychange", onVisible);
    const stopClearing = clearDraftsWithOtherTabs();
    const stop = onLoggedOut(() => setSession({ status: "guest" }));
    return () => {
      document.removeEventListener("visibilitychange", onVisible);
      stop();
      stopClearing();
    };
  }, [reload]);

  const value = useMemo(
    () => ({
      session,
      reload,
      setProfile: (member: Member) => setSession(toSession(member)),
    }),
    [session, reload],
  );
  return <SessionContext value={value}>{children}</SessionContext>;
}
