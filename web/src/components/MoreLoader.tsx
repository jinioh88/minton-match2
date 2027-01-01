"use client";

import { useEffect, useRef } from "react";
import { LoadError } from "./PageLayout";
import { Loading } from "./Spinner";

/** 목록 끝에 다가오면 다음 쪽을 부른다. 실패하면 그 자리에서 다시 시도한다. */
export function MoreLoader({
  count,
  error,
  onMore,
}: {
  /** 지금까지 불러온 수. 늘어날 때마다 끝이 보이는지 다시 본다. */
  count: number;
  error: string | null;
  onMore: () => void;
}) {
  const end = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!end.current || error) return;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) onMore();
      },
      { rootMargin: "400px" },
    );
    observer.observe(end.current);
    return () => observer.disconnect();
  }, [count, error, onMore]);

  if (error) return <LoadError message={error} onRetry={onMore} />;
  return (
    <div ref={end}>
      <Loading />
    </div>
  );
}
