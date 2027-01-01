"use client";

import Link from "next/link";
import { useId } from "react";
import styles from "./AppButton.module.css";
import { Spinner } from "./Spinner";

type Kind = "primary" | "secondary" | "danger";

type Props = {
  children: string;
  onClick?: () => void;
  type?: "button" | "submit";
  kind?: Kind;
  /** 처리 중에는 다시 누를 수 없다. */
  loading?: boolean;
  /** 누를 수 없는 이유. 있으면 버튼을 막고 위에 보여준다. */
  disabledReason?: string;
  /** 누를 수 없고 글자가 곧 이유인 버튼. */
  blocked?: boolean;
};

/** 너비를 채우는 버튼. */
export function AppButton({
  children,
  onClick,
  type = "button",
  kind = "primary",
  loading = false,
  disabledReason,
  blocked: blockedByLabel = false,
}: Props) {
  const reasonId = useId();
  const hasReason = !loading && disabledReason !== undefined;
  const blocked = hasReason || (!loading && blockedByLabel);

  return (
    <div className={styles.wrapper}>
      {hasReason && (
        <p id={reasonId} className={styles.reason}>
          {disabledReason}
        </p>
      )}
      <button
        type={type}
        className={`${styles.button} ${blocked ? styles.disabled : styles[kind]}`}
        // disabled를 쓰면 초점이 사라져 이유를 들을 수 없다.
        aria-disabled={blocked || loading || undefined}
        aria-describedby={hasReason ? reasonId : undefined}
        onClick={(event) => {
          if (blocked || loading) event.preventDefault();
          else onClick?.();
        }}
      >
        {loading ? <Spinner label={`${children} 처리 중`} /> : children}
      </button>
    </div>
  );
}

/** 다른 화면으로 가는 버튼. */
export function AppButtonLink({
  href,
  children,
  kind = "primary",
  onClick,
}: {
  href: string;
  children: string;
  kind?: Kind;
  onClick?: () => void;
}) {
  return (
    <Link href={href} onClick={onClick} className={`${styles.button} ${styles[kind]}`}>
      {children}
    </Link>
  );
}
