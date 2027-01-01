import { fireEvent, render, screen } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { MeetupCalendar } from "./MeetupCalendar";

const day = (name: string) => screen.getByRole("button", { name });
const press = (key: string) => fireEvent.keyDown(document.activeElement!, { key });

test("지난 날과 60일 뒤가 넘는 날은 고를 수 없고 해가 바뀌는 달도 맞다", () => {
  const onSelect = vi.fn();
  render(<MeetupCalendar today="2026-12-30" selected={null} onSelect={onSelect} />);
  expect(screen.getByText("2026년 12월")).toBeVisible();
  fireEvent.click(day("12월 29일 화요일"));
  expect(onSelect).not.toHaveBeenCalled();
  fireEvent.click(day("12월 30일 수요일"));
  expect(onSelect).toHaveBeenLastCalledWith("2026-12-30");
  fireEvent.click(day("이전 달"));
  expect(screen.getByText("2026년 12월")).toBeVisible();

  fireEvent.click(day("다음 달"));
  expect(screen.getByText("2027년 1월")).toBeVisible();
  // 1월 1일은 금요일이라 앞의 다섯 칸이 빈다.
  expect(screen.getAllByRole("row")[0].querySelectorAll("td:empty")).toHaveLength(5);
  fireEvent.click(day("다음 달"));
  onSelect.mockClear();
  fireEvent.click(day("2월 28일 일요일"));
  expect(onSelect).toHaveBeenLastCalledWith("2027-02-28");
  fireEvent.click(day("다음 달"));
  expect(screen.getByText("2027년 2월")).toBeVisible();
});

test("모임이 있는 날은 수까지 읽힌다", () => {
  render(
    <MeetupCalendar
      today="2026-12-30"
      selected="2026-12-31"
      counts={{ "2026-12-31": 2 }}
      onSelect={() => {}}
    />,
  );
  expect(day("12월 31일 목요일, 모임 2개")).toHaveAttribute("aria-pressed", "true");
});

test("방향키로 달을 넘겨 옮기고 고를 수 있는 날에서 멈춘다", () => {
  render(<MeetupCalendar today="2026-12-30" selected={null} onSelect={() => {}} />);
  day("12월 30일 수요일").focus();
  press("ArrowLeft");
  expect(day("12월 30일 수요일")).toHaveFocus();
  press("ArrowDown");
  expect(day("1월 6일 수요일")).toHaveFocus();
  press("End");
  expect(day("1월 9일 토요일")).toHaveFocus();
  press("PageDown");
  press("PageDown");
  expect(day("2월 28일 일요일")).toHaveFocus();
  expect(screen.getAllByRole("button").filter(({ tabIndex }) => tabIndex === 0)).toHaveLength(3);
});
