import { useCallback, useEffect, useSyncExternalStore } from "react";
import { ApiError, errorMessage, requestAsViewer } from "./api-client";

type Page<T> = { items: T[]; nextCursor: string | null };

export type Pages<T> = {
  /** 누가 어떤 조건으로 본 목록인지. */
  key: string;
  items: T[];
  cursor: string | null;
  loading: boolean;
  error: string | null;
  /** 이어서 불러오다 난 오류. 보던 목록은 남는다. */
  moreError: string | null;
};

/**
 * 나눠 불러오는 목록. 다른 화면에 다녀와도 남아 있어 보던 자리로 돌아올 수 있다.
 * 내용이 바뀌는 일을 했으면 `drop`으로 버린다.
 */
export function createPagedList<T>(idOf: (item: T) => number) {
  let pages: Pages<T> | null = null;
  let latest = 0;
  const listeners = new Set<() => void>();
  const subscribe = (listener: () => void) => {
    listeners.add(listener);
    return () => listeners.delete(listener);
  };
  const set = (next: Pages<T> | null) => {
    pages = next;
    listeners.forEach((listener) => listener());
  };

  /** 처음부터 읽는다. `quiet`면 새 목록이 올 때까지 보던 것을 그대로 둔다. */
  async function load(key: string, path: string, quiet = false) {
    const id = ++latest;
    const empty = { key, items: [], cursor: null, loading: true, error: null, moreError: null };
    if (!quiet) set(empty);
    try {
      const { items, nextCursor } = await requestAsViewer<Page<T>>(path);
      if (id === latest) set({ ...empty, items, cursor: nextCursor, loading: false });
    } catch (error) {
      if (id !== latest) return;
      // 보던 것이 있으면 그대로 둔다. 이어서 불러오던 것은 여기서 멈췄다.
      if (quiet && pages) return set({ ...pages, loading: false });
      set({ ...empty, loading: false, error: errorMessage(error) });
    }
  }

  async function loadMore(path: string) {
    if (!pages || pages.loading || pages.cursor === null) return;
    const before = pages;
    const id = ++latest;
    set({ ...before, loading: true, moreError: null });
    const separator = path.includes("?") ? "&" : "?";
    const cursor = new URLSearchParams({ cursor: pages.cursor });
    try {
      const page = await requestAsViewer<Page<T>>(`${path}${separator}${cursor}`);
      if (id !== latest) return;
      // 읽는 사이에 글이 늘어나면 같은 글이 다음 쪽에 다시 올 수 있다.
      const seen = new Set(before.items.map(idOf));
      const added = page.items.filter((item) => !seen.has(idOf(item)));
      set({
        ...before,
        items: [...before.items, ...added],
        cursor: page.nextCursor,
        loading: false,
        moreError: null,
      });
    } catch (error) {
      if (id !== latest) return;
      // 그사이 로그인 상태가 바뀌면 이어 읽을 수 없다.
      if (error instanceof ApiError && error.code === "INVALID_CURSOR") {
        return load(before.key, path);
      }
      set({ ...before, loading: false, moreError: errorMessage(error) });
    }
  }

  /** `path`가 `null`이면 아직 읽지 않는다. */
  function usePagedList(viewer: string | null, path: string | null) {
    const current = useSyncExternalStore(
      subscribe,
      () => pages,
      () => null,
    );
    const key = viewer === null || path === null ? null : `${viewer} ${path}`;

    useEffect(() => {
      if (key !== null && path !== null && current?.key !== key) void load(key, path);
    }, [key, path, current]);

    return {
      // 조건이나 로그인 상태가 바뀌었으면 앞의 목록은 보여주지 않는다.
      pages: current?.key === key ? current : null,
      reload: useCallback(
        (quiet = false) => {
          if (key !== null && path !== null) void load(key, path, quiet);
        },
        [key, path],
      ),
      loadMore: useCallback(() => {
        if (path !== null) void loadMore(path);
      }, [path]),
    };
  }

  return { usePagedList, drop: () => set(null) };
}
