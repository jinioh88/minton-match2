const BASE = "http://site.invalid";

/** 로그인을 마치고 돌아갈 주소. 이 사이트 안의 화면만 받고, 아니면 첫 화면으로 보낸다. */
export function safePath(value: unknown): string {
  if (typeof value !== "string" || !value.startsWith("/")) return "/";
  let url: URL;
  try {
    url = new URL(value, BASE);
  } catch {
    return "/";
  }
  const path = url.pathname + url.search + url.hash;
  // `/.//evil.com`처럼 정리하고 나면 다른 사이트가 되는 주소도 막는다.
  if (url.origin !== BASE || path.startsWith("//")) return "/";
  if (/^\/(api|login|signup)(\/|$)/.test(url.pathname)) return "/";
  return path;
}

/** 돌아갈 주소를 붙인다. */
export function withFrom(path: string, from: string): string {
  return from === "/" ? path : `${path}?${new URLSearchParams({ from })}`;
}
