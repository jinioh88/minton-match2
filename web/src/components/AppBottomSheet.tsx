"use client";

import { useEffect, useId, useRef } from "react";
import { addLayer } from "@/lib/history-layers";
import { AppButton } from "./AppButton";
import styles from "./AppBottomSheet.module.css";

type Props = {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  footer?: React.ReactNode;
};

/** 아래에서 올라오는 창. 바깥을 누르거나 Esc를 누르거나 뒤로 가면 닫힌다. */
export function AppBottomSheet({ open, onClose, title, children, footer }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const close = useRef(onClose);
  const titleId = useId();

  useEffect(() => {
    close.current = onClose;
  });

  useEffect(() => {
    const element = dialog.current;
    if (!open || !element) return;
    element.showModal();
    const removeLayer = addLayer(() => close.current());
    return () => {
      // 닫으면 브라우저가 창을 열기 전의 자리로 초점을 돌려준다.
      element.close();
      removeLayer();
    };
  }, [open]);

  return (
    <dialog
      ref={dialog}
      className={styles.sheet}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClick={(event) => {
        // 창 안쪽은 .content가 모두 덮으므로 dialog 자신을 누른 것은 바깥을 누른 것이다.
        if (event.target === event.currentTarget) onClose();
      }}
    >
      {open && (
        <div className={styles.content}>
          <h2 id={titleId} className={styles.title}>
            {title}
          </h2>
          <div className={styles.body}>{children}</div>
          {footer && <div className={styles.footer}>{footer}</div>}
        </div>
      )}
    </dialog>
  );
}

/** 꼭 읽어야 하는 결과를 알린다. */
export function NoticeSheet({
  open,
  onClose,
  title,
  children,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
}) {
  return (
    <AppBottomSheet
      open={open}
      onClose={onClose}
      title={title}
      footer={<AppButton onClick={onClose}>확인했어요</AppButton>}
    >
      {children}
    </AppBottomSheet>
  );
}

/** 되돌릴 수 없거나 다른 사람에게 알리는 일을 확인받는다. 처리하는 동안에는 닫히지 않는다. */
export function ConfirmSheet({
  open,
  onClose,
  title,
  children,
  confirmLabel,
  kind = "danger",
  blocked = false,
  onConfirm,
  loading = false,
  error,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  confirmLabel: string;
  kind?: "primary" | "danger";
  /** 누를 수 없고 `confirmLabel`이 곧 이유다. */
  blocked?: boolean;
  onConfirm: () => void;
  loading?: boolean;
  error?: string | null;
}) {
  const close = () => {
    if (!loading) onClose();
  };
  return (
    <AppBottomSheet
      open={open}
      onClose={close}
      title={title}
      footer={
        <>
          <AppButton kind="secondary" onClick={close}>
            그대로 두기
          </AppButton>
          <AppButton kind={kind} blocked={blocked} loading={loading} onClick={onConfirm}>
            {confirmLabel}
          </AppButton>
        </>
      }
    >
      {children}
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
    </AppBottomSheet>
  );
}
