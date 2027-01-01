import { useRef, useState } from "react";
import { NoticeSheet } from "@/components/AppBottomSheet";
import { ApiError, errorMessage } from "@/lib/api-client";
import { dropMeetupLists } from "./list";

type Options = {
  failTitle: string;
  /** 이미 처리됐다는 뜻의 오류. 앞서 답을 놓친 요청이면 성공으로 본다. */
  doneCodes?: string[];
  /** 그 오류만으로는 처리됐는지 알 수 없을 때, 앞서 답을 놓친 요청이 처리됐는지 확인한다. */
  confirmDone?: () => Promise<boolean>;
};

/** `failed`면 그 자리에서 다시 누를 수 있다. `refused`면 상황이 바뀌어 처리되지 않았다. */
type Result = "done" | "refused" | "failed";

/**
 * 신청, 승인, 취소처럼 모임을 바꾸는 요청을 보낸다. 처리하는 동안에는 다시 보내지 않는다.
 * 처리됐거나 상황이 바뀌었으면 `refresh`로 화면을 새로 읽는다.
 */
export function useMeetupAction<Name extends string>(refresh?: () => Promise<void>) {
  const [acting, setActing] = useState<Name | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<{ title: string; message: string; close: () => void }>();
  const busy = useRef(false);
  /** 답을 받지 못한 요청. 서버는 처리했을 수 있다. */
  const unconfirmed = useRef(new Set<Name>());

  const run = async (
    name: Name,
    send: () => Promise<unknown>,
    { failTitle, doneCodes = [], confirmDone = async () => true }: Options,
  ): Promise<Result> => {
    let refused: string | null = null;
    try {
      await send();
    } catch (error) {
      if (!(error instanceof ApiError)) {
        setError(errorMessage(error));
        return "failed";
      }
      let done = false;
      if (unconfirmed.current.has(name) && doneCodes.includes(error.code)) {
        try {
          done = await confirmDone();
        } catch (error) {
          setError(errorMessage(error));
          return "failed";
        }
      }
      if (!done) {
        if (error.status === 0 || error.status >= 500) unconfirmed.current.add(name);
        const changed =
          [400, 404, 409].includes(error.status) && Object.keys(error.fields).length === 0;
        if (!changed) {
          setError(Object.values(error.fields)[0] ?? error.message);
          return "failed";
        }
        refused = error.message;
      }
    }
    unconfirmed.current.delete(name);
    dropMeetupLists();
    await refresh?.();
    if (refused === null) return "done";
    const message = refused;
    await new Promise<void>((close) => setNotice({ title: failTitle, message, close }));
    setNotice(undefined);
    return "refused";
  };

  const act = async (
    name: Name,
    send: () => Promise<unknown>,
    options: Options,
  ): Promise<Result> => {
    if (busy.current) return "failed";
    busy.current = true;
    setActing(name);
    setError(null);
    try {
      return await run(name, send, options);
    } finally {
      busy.current = false;
      setActing(null);
    }
  };

  return {
    act,
    acting,
    error,
    notice: (
      <NoticeSheet
        open={notice !== undefined}
        onClose={() => notice?.close()}
        title={notice?.title ?? ""}
      >
        <p>{notice?.message}</p>
      </NoticeSheet>
    ),
  };
}
