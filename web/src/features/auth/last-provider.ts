import { useSyncExternalStore } from "react";

const KEY = "lastLoginProvider";
const subscribe = () => () => {};

/** 마지막에 쓴 로그인 수단을 이 브라우저에 남긴다. 지금은 카카오뿐이다. */
export function rememberProvider() {
  try {
    localStorage.setItem(KEY, "KAKAO");
  } catch {
    // 저장할 수 없는 브라우저에서는 보여주지 않는다.
  }
}

function read(): string | null {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}

export const useLastProvider = () => useSyncExternalStore(subscribe, read, () => null);
