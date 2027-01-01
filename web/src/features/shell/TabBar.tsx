"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { dropMeetupList } from "@/features/meetup/list";
import styles from "./shell.module.css";

const TABS = [
  { href: "/", label: "찾기", icon: "M16 16l5 5M18 10.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 0 1 15 0z" },
  { href: "/my-meetups", label: "내 모임", icon: "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4" },
  { href: "/chat", label: "채팅", icon: "M4 5h16v11H9l-5 4z" },
  {
    href: "/me",
    label: "내 정보",
    icon: "M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM4 21c0-4 3.5-6 8-6s8 2 8 6",
  },
];

export function TabBar() {
  const pathname = usePathname();
  return (
    <nav aria-label="주요 화면">
      <ul className={styles.tabs}>
        {TABS.map(({ href, label, icon }) => (
          <li key={href}>
            <Link
              href={href}
              className={styles.tab}
              aria-current={pathname === href ? "page" : undefined}
              // 탭으로 열면 새로 읽는다. 상세에서 뒤로 오면 보던 목록이 그대로다.
              onClick={href === "/" ? dropMeetupList : undefined}
            >
              <svg viewBox="0 0 24 24" aria-hidden>
                <path d={icon} />
              </svg>
              {label}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
