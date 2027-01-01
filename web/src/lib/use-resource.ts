import { useCallback, useEffect, useRef, useState } from "react";
import { requestAsViewer } from "./api-client";

type State<T> = { key: string; data?: T; error?: unknown };

/**
 * 보는 사람에 따라 다른 내용을 읽는다. 다른 탭이나 앱에 다녀오면 다시 읽는다.
 * 보는 사람이 바뀌면 앞사람에게 보인 내용은 바로 사라진다. `viewer`가 `null`이면 읽지 않는다.
 */
export function useResource<T>(viewer: string | null, path: string) {
  const [state, setState] = useState<State<T> | null>(null);
  const latest = useRef(0);
  const key = viewer === null ? null : `${viewer} ${path}`;

  const load = useCallback(async () => {
    if (key === null) return;
    const id = ++latest.current;
    try {
      const data = await requestAsViewer<T>(path);
      if (id === latest.current) setState({ key, data });
    } catch (error) {
      if (id !== latest.current) return;
      // 이미 보고 있는 내용은 연결 오류로 지우지 않는다.
      setState((before) =>
        before?.key === key && before.data !== undefined ? before : { key, error },
      );
    }
  }, [key, path]);

  useEffect(() => {
    void load();
    const onVisible = () => {
      if (document.visibilityState === "visible") void load();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, [load]);

  const current = state !== null && state.key === key ? state : null;
  return {
    data: current?.data,
    error: current?.error,
    reload: load,
    retry: () => {
      setState(null);
      void load();
    },
  };
}
