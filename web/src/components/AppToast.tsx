"use client";

import { createContext, useCallback, useContext, useEffect, useState } from "react";
import styles from "./AppToast.module.css";

const DURATION = 4000;

type Toast = { id: number; message: string };

const ShowContext = createContext<(message: string) => void>(() => {});
const ToastContext = createContext<Toast | null>(null);

/** 결과를 잠깐 알린다. 오류나 꼭 읽어야 하는 내용에는 쓰지 않는다. */
export const useToast = () => useContext(ShowContext);

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toast, setToast] = useState<Toast | null>(null);
  const show = useCallback(
    (message: string) => setToast((before) => ({ id: (before?.id ?? 0) + 1, message })),
    [],
  );

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), DURATION);
    return () => clearTimeout(timer);
  }, [toast]);

  return (
    <ShowContext value={show}>
      <ToastContext value={toast}>{children}</ToastContext>
      {/* 화면이 바뀌어도 읽히도록 낭독기용 글은 늘 같은 자리에 둔다. */}
      <p role="status" className="visually-hidden">
        {toast?.message}
      </p>
    </ShowContext>
  );
}

/** 토스트가 뜨는 자리. 아래 버튼을 가리지 않도록 `BottomBar`가 버튼 위에 둔다. */
export function ToastSlot() {
  const toast = useContext(ToastContext);
  if (!toast) return null;
  return (
    <div className={styles.slot} aria-hidden>
      <p key={toast.id} className={styles.toast}>
        {toast.message}
      </p>
    </div>
  );
}
