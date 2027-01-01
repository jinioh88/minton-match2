/**
 * 적던 내용을 이 탭에만 잠시 둔다. 카카오 로그인을 다녀오거나 새로 고쳐도 남고 탭을 닫으면 사라진다.
 * 다른 회원으로 로그인하면 앞사람의 것은 지운다.
 */
const PREFIX = "draft:";
const CHANNEL = "logout";

type Saved<T> = { memberId: number; value: T };

const storage = () => (typeof window === "undefined" ? undefined : window.sessionStorage);

export function saveDraft<T>(name: string, memberId: number, value: T): void {
  try {
    storage()?.setItem(PREFIX + name, JSON.stringify({ memberId, value } satisfies Saved<T>));
  } catch {
    // 저장 공간을 막은 브라우저에서는 화면에만 남는다.
  }
}

export function loadDraft<T>(name: string, memberId: number): T | null {
  try {
    const saved = JSON.parse(storage()?.getItem(PREFIX + name) ?? "null") as Saved<T> | null;
    if (saved?.memberId === memberId) return saved.value;
    clearDraft(name);
  } catch {
    clearDraft(name);
  }
  return null;
}

export function clearDraft(name: string): void {
  try {
    storage()?.removeItem(PREFIX + name);
  } catch {
    // 저장한 적도 없다.
  }
}

function clearAll() {
  try {
    for (const key of Object.keys(storage() ?? {})) {
      if (key.startsWith(PREFIX)) storage()?.removeItem(key);
    }
  } catch {
    // 저장한 적도 없다.
  }
}

/** 로그아웃할 때 모두 지운다. 다른 탭에서 적던 것도 지운다. */
export function clearDrafts(): void {
  clearAll();
  if (typeof BroadcastChannel === "undefined") return;
  const channel = new BroadcastChannel(CHANNEL);
  channel.postMessage(null);
  channel.close();
}

/** 다른 탭에서 로그아웃하면 이 탭에서 적던 것도 지운다. */
export function clearDraftsWithOtherTabs(): () => void {
  if (typeof BroadcastChannel === "undefined") return () => {};
  const channel = new BroadcastChannel(CHANNEL);
  channel.onmessage = clearAll;
  return () => channel.close();
}
