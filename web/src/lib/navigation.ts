import { clearLayers } from "./history-layers";

type NavigationEntry = { url: string | null; index: number };
type NavigationApi = { currentEntry: NavigationEntry | null; entries: () => NavigationEntry[] };

/** 브라우저에서 바로 앞의 화면. 다른 사이트이거나 알 수 없는 브라우저면 `null`이다. */
function previousPath(): string | null {
  const { navigation } = window as unknown as { navigation?: NavigationApi };
  const current = navigation?.currentEntry;
  if (!navigation || !current) return null;
  const previous = navigation.entries().find(({ index }) => index === current.index - 1);
  return previous?.url ? new URL(previous.url).pathname : null;
}

/** 뒤로 가면 이 사이트의 화면이 나오는지. 로그인과 가입은 돌아갈 화면으로 보지 않는다. */
export function canGoBack(): boolean {
  const path = previousPath();
  return path !== null && !/^\/(login|signup)(\/|$)/.test(path);
}

type Router = {
  back: () => void;
  push: (path: string) => void;
  replace: (path: string) => void;
};

/** 하던 일을 마치고 `path`로 돌아간다. 뒤로 가도 지금 화면이 다시 나오지 않는다. */
export async function returnTo(router: Router, path: string): Promise<void> {
  await clearLayers();
  if (previousPath() === path) router.back();
  else router.replace(path);
}

/** `path`를 연다. 바로 앞의 화면이면 돌아가서, 두 화면을 오갈 때 방문 기록이 쌓이지 않게 한다. */
export function openPath(router: Router, path: string): void {
  if (previousPath() === path) router.back();
  else router.push(path);
}

let restored = false;
if (typeof window !== "undefined") {
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) restored = true;
  });
}

/** 다른 사이트나 새로 읽은 화면에서 뒤로 가기로 이 문서를 열었는지. */
export function cameBack(): boolean {
  const [entry] = performance.getEntriesByType("navigation") as PerformanceNavigationTiming[];
  return restored || entry?.type === "back_forward";
}
