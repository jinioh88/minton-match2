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
};

/** 너비를 채우는 버튼. */
export function AppButton({
  children,
  onClick,
  type = "button",
  kind = "primary",
  loading = false,
  disabledReason,
}: Props) {
  const reasonId = useId();
  const blocked = !loading && disabledReason !== undefined;

  return (
    <div className={styles.wrapper}>
      {blocked && (
        <p id={reasonId} className={styles.reason}>
          {disabledReason}
        </p>
      )}
      <button
        type={type}
        className={`${styles.button} ${blocked ? styles.disabled : styles[kind]}`}
        // disabled를 쓰면 초점이 사라져 이유를 들을 수 없다.
        aria-disabled={blocked || loading || undefined}
        aria-describedby={blocked ? reasonId : undefined}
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
}: {
  href: string;
  children: string;
  kind?: Kind;
}) {
  return (
    <Link href={href} className={`${styles.button} ${styles[kind]}`}>
      {children}
    </Link>
  );
}
