import { act, renderHook, waitFor } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { createPagedList } from "./paged-list";

type Item = { id: number };
type Reply = { items: Item[]; nextCursor: string | null };

/** 주소마다 답을 정해 둔다. 답이 함수면 부를 때 정한다. */
function server(replies: Record<string, () => Promise<Response> | Response>) {
  const calls: string[] = [];
  vi.stubGlobal("fetch", async (path: string) => {
    calls.push(path);
    return replies[path]();
  });
  return calls;
}
const page = (ids: number[], nextCursor: string | null = null) =>
  Response.json({ items: ids.map((id) => ({ id })), nextCursor } satisfies Reply);
const error = (code: string, status = 400) => Response.json({ code, message: code }, { status });
const ids = (pages: { items: Item[] } | null) => pages?.items.map(({ id }) => id);

const open = (path = "/a") => {
  const list = createPagedList<Item>(({ id }) => id);
  const hook = renderHook(
    ({ viewer, path }: { viewer: string; path: string }) => list.usePagedList(viewer, path),
    { initialProps: { viewer: "guest", path } },
  );
  return { list, ...hook };
};

afterEach(() => vi.unstubAllGlobals());

test("이어서 불러오고 같은 글은 한 번만 보여준다", async () => {
  server({ "/a": () => page([1, 2], "x+y"), "/a?cursor=x%2By": () => page([2, 3]) });
  const { result } = open();
  await waitFor(() => expect(ids(result.current.pages)).toEqual([1, 2]));
  act(() => result.current.loadMore());
  await waitFor(() => expect(ids(result.current.pages)).toEqual([1, 2, 3]));
  expect(result.current.pages?.cursor).toBeNull();
});

test("이어서 불러오다 실패하면 보던 목록은 남고 다시 시도할 수 있다", async () => {
  let broken = true;
  server({
    "/a": () => page([1], "x"),
    "/a?cursor=x": () => (broken ? error("INTERNAL_ERROR", 500) : page([2])),
  });
  const { result } = open();
  await waitFor(() => expect(ids(result.current.pages)).toEqual([1]));
  act(() => result.current.loadMore());
  await waitFor(() => expect(result.current.pages?.moreError).toBeTruthy());
  expect(ids(result.current.pages)).toEqual([1]);
  broken = false;
  act(() => result.current.loadMore());
  await waitFor(() => expect(ids(result.current.pages)).toEqual([1, 2]));
});

test("자리표를 쓸 수 없게 되면 처음부터 다시 읽는다", async () => {
  let first = true;
  server({
    "/a": () => (first ? page([1], "x") : page([5])),
    "/a?cursor=x": () => {
      first = false;
      return error("INVALID_CURSOR");
    },
  });
  const { result } = open();
  await waitFor(() => expect(ids(result.current.pages)).toEqual([1]));
  act(() => result.current.loadMore());
  await waitFor(() => expect(ids(result.current.pages)).toEqual([5]));
});

test("조건을 빠르게 바꾸면 늦게 온 앞의 결과는 버린다", async () => {
  let finish = () => {};
  server({
    "/a": () =>
      new Promise((resolve) => {
        finish = () => resolve(page([1]));
      }),
    "/b": () => page([2]),
  });
  const { result, rerender } = open();
  rerender({ viewer: "guest", path: "/b" });
  await waitFor(() => expect(ids(result.current.pages)).toEqual([2]));
  await act(async () => finish());
  expect(ids(result.current.pages)).toEqual([2]);
});

test("다녀와도 남아 있고, 보는 사람이 바뀌거나 버리면 새로 읽는다", async () => {
  const calls = server({ "/a": () => page([1]) });
  const { list, result, unmount } = open();
  await waitFor(() => expect(ids(result.current.pages)).toEqual([1]));
  unmount();
  const again = renderHook(() => list.usePagedList("guest", "/a"));
  expect(ids(again.result.current.pages)).toEqual([1]);
  expect(calls).toHaveLength(1);

  act(() => list.drop());
  await waitFor(() => expect(calls).toHaveLength(2));
  await waitFor(() => expect(ids(again.result.current.pages)).toEqual([1]));
  again.unmount();

  const member = renderHook(() => list.usePagedList("7", "/a"));
  // 앞사람에게 보인 글은 잠깐도 나오지 않는다.
  expect(ids(member.result.current.pages)).toEqual([]);
  await waitFor(() => expect(calls).toHaveLength(3));
});
