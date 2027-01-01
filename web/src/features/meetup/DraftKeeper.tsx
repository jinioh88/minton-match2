"use client";

import { usePathname } from "next/navigation";
import { useEffect } from "react";
import { clearLeftDrafts } from "@/lib/drafts";

/** 화면을 옮길 때마다, 돌아오지 않을 화면에서 적던 내용을 지운다. */
export function DraftKeeper() {
  const pathname = usePathname();
  useEffect(() => clearLeftDrafts(pathname), [pathname]);
  return null;
}
