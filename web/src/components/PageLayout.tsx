"use client";

import { ToastSlot } from "./AppToast";
import { AppButton } from "./AppButton";
import styles from "./PageLayout.module.css";

type Props = {
  title?: string;
  /** 있으면 제목 왼쪽에 뒤로 버튼을 보여준다. */
  onBack?: () => void;
  /** 제목 오른쪽의 버튼. */
  action?: React.ReactNode;
  /** 아래에 고정된 버튼. */
  footer?: React.ReactNode;
  /** 특정 항목에 붙일 수 없는 오류. 버튼 바로 위에 보여준다. */
  error?: string | null;
  children: React.ReactNode;
};

export function PageLayout({ title, onBack, action, footer, error, children }: Props) {
  return (
    <>
      {(title || onBack) && (
        <header className={styles.header}>
          {onBack && (
            <button type="button" className={styles.back} aria-label="뒤로" onClick={onBack}>
              <svg viewBox="0 0 24 24" aria-hidden>
                <path d="M15 5l-7 7 7 7" />
              </svg>
            </button>
          )}
          {title && <h1 className={styles.title}>{title}</h1>}
          {action && <div className={styles.action}>{action}</div>}
        </header>
      )}
      <main className={styles.main}>
        {children}
        {!footer && error && <ErrorText>{error}</ErrorText>}
      </main>
      {footer && (
        <BottomBar>
          <div className={styles.footer}>
            {error && <ErrorText>{error}</ErrorText>}
            {footer}
          </div>
        </BottomBar>
      )}
    </>
  );
}

/** 화면 아래에 붙는 자리. 토스트는 이 위에 뜬다. */
export function BottomBar({ children }: { children: React.ReactNode }) {
  return (
    <div className={styles.bottom}>
      <ToastSlot />
      {children}
    </div>
  );
}

export function ErrorText({ children }: { children: string }) {
  return (
    <p role="alert" className={styles.error}>
      {children}
    </p>
  );
}

/** 불러오지 못했을 때 이유와 다시 시도 버튼을 보여준다. */
export function LoadError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div className={styles.loadError}>
      <ErrorText>{message}</ErrorText>
      <AppButton kind="secondary" onClick={onRetry}>
        다시 불러오기
      </AppButton>
    </div>
  );
}
