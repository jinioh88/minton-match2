import { useCallback, useEffect, useState } from "react";
import { errorMessage, request } from "@/lib/api-client";

type State<T> = { data?: T; error?: string };

// 급수와 동네는 바뀌지 않으므로 한 번만 불러온다.
const cache = new Map<string, unknown>();

/** 급수와 동네처럼 모두에게 같은 목록을 불러온다. */
export function useReference<T>(path: "/api/skill-levels" | "/api/areas") {
  const [state, setState] = useState<State<T>>(() => ({ data: cache.get(path) as T | undefined }));

  const load = useCallback(async () => {
    if (cache.has(path)) return;
    try {
      const data = await request<T>("GET", path);
      cache.set(path, data);
      setState({ data });
    } catch (error) {
      setState({ error: errorMessage(error) });
    }
  }, [path]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에 바꾼다
    void load();
  }, [load]);

  return {
    ...state,
    retry: () => {
      setState({});
      void load();
    },
  };
}
