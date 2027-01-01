"use client";

import { useEffect, useRef, useState } from "react";
import { addDays, dateLabel, weekdayLabel, weekdayOf } from "@/lib/korea-time";
import styles from "./MeetupCalendar.module.css";
import { MAX_MEETUP_DAYS } from "./meetup";

type Props = {
  today: string;
  selected: string | null;
  onSelect: (day: string) => void;
  /** 날짜마다 모임이 몇 개인지. 있는 날에 점을 찍는다. */
  counts?: Record<string, number>;
};

const firstOf = (day: string) => `${day.slice(0, 7)}-01`;
/** 다음 달 1일. */
const nextMonth = (first: string) => firstOf(addDays(first, 31));
const previousMonth = (first: string) => firstOf(addDays(first, -1));

const MOVES: Record<string, (day: string) => string> = {
  ArrowLeft: (day) => addDays(day, -1),
  ArrowRight: (day) => addDays(day, 1),
  ArrowUp: (day) => addDays(day, -7),
  ArrowDown: (day) => addDays(day, 7),
  Home: (day) => addDays(day, -weekdayOf(day)),
  End: (day) => addDays(day, 6 - weekdayOf(day)),
  PageUp: (day) => addDays(day, -28),
  PageDown: (day) => addDays(day, 28),
};

/** 오늘부터 60일 뒤까지 고르는 달력. 방향키로 날짜를 옮긴다. */
export function MeetupCalendar({ today, selected, onSelect, counts = {} }: Props) {
  const last = addDays(today, MAX_MEETUP_DAYS);
  const clamp = (day: string) => (day < today ? today : day > last ? last : day);
  const [month, setMonth] = useState(firstOf(clamp(selected ?? today)));
  // 달력에서 Tab으로 들어올 수 있는 날은 하나다.
  const [current, setCurrent] = useState(clamp(selected ?? today));
  const grid = useRef<HTMLTableElement>(null);
  const moved = useRef(false);

  useEffect(() => {
    if (!moved.current) return;
    moved.current = false;
    grid.current?.querySelector<HTMLElement>('[tabindex="0"]')?.focus();
  }, [current]);

  const show = (first: string) => {
    setMonth(first);
    setCurrent(clamp(first));
  };

  const end = nextMonth(month);
  const days: (string | null)[] = Array(weekdayOf(month)).fill(null);
  for (let day = month; day < end; day = addDays(day, 1)) days.push(day);
  while (days.length % 7 !== 0) days.push(null);
  const weeks = Array.from({ length: days.length / 7 }, (_, row) =>
    days.slice(row * 7, row * 7 + 7),
  );

  const turn = (label: string, path: string, blocked: boolean, first: string) => (
    <button
      type="button"
      className={styles.turn}
      aria-label={label}
      aria-disabled={blocked || undefined}
      onClick={() => {
        if (!blocked) show(first);
      }}
    >
      <svg viewBox="0 0 24 24" aria-hidden>
        <path d={path} />
      </svg>
    </button>
  );

  return (
    <div>
      <div className={styles.head}>
        {turn("이전 달", "M15 5l-7 7 7 7", month <= firstOf(today), previousMonth(month))}
        <p className={styles.month} aria-live="polite">
          {month.slice(0, 4)}년 {Number(month.slice(5, 7))}월
        </p>
        {turn("다음 달", "M9 5l7 7-7 7", end > last, end)}
      </div>
      <table
        ref={grid}
        role="grid"
        aria-label="날짜"
        className={styles.grid}
        onKeyDown={(event) => {
          const move = MOVES[event.key];
          if (!move) return;
          event.preventDefault();
          const next = clamp(move(current));
          moved.current = next !== current;
          setMonth(firstOf(next));
          setCurrent(next);
        }}
      >
        <thead aria-hidden>
          <tr>
            {[..."일월화수목금토"].map((name) => (
              <th key={name}>{name}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {weeks.map((week, row) => (
            <tr key={row}>
              {week.map((day, column) => {
                if (!day) return <td key={column} />;
                const count = counts[day] ?? 0;
                const blocked = day < today || day > last;
                return (
                  <td key={column} aria-selected={day === selected}>
                    <button
                      type="button"
                      className={styles.day}
                      tabIndex={day === current ? 0 : -1}
                      aria-label={
                        `${dateLabel(day)} ${weekdayLabel(day)}요일` +
                        (count > 0 ? `, 모임 ${count}개` : "")
                      }
                      aria-disabled={blocked || undefined}
                      aria-pressed={day === selected}
                      onClick={() => {
                        if (!blocked) onSelect(day);
                      }}
                    >
                      {Number(day.slice(8))}
                      {count > 0 && <span className={styles.dot} />}
                    </button>
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
