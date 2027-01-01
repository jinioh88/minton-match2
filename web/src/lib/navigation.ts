type NavigationEntry = { url: string | null; index: number };
type NavigationApi = { currentEntry: NavigationEntry | null; entries: () => NavigationEntry[] };

/**
 * 브라우저에서 바로 앞의 화면이 이 사이트의 화면인지. 로그인과 가입은 돌아갈 화면으로 보지 않는다.
 * 알 수 없는 브라우저에서는 `false`다.
 */
export function canGoBack(): boolean {
  const { navigation } = window as unknown as { navigation?: NavigationApi };
  const current = navigation?.currentEntry;
  if (!navigation || !current) return false;
  const previous = navigation.entries().find(({ index }) => index === current.index - 1);
  if (!previous?.url) return false;
  return !/^\/(login|signup)(\/|$)/.test(new URL(previous.url).pathname);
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
