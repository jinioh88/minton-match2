import { act, fireEvent, render, screen } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { AppButton } from "./AppButton";
import { AppChip } from "./AppChip";
import { AppPickField } from "./AppPickField";
import { AppStepper } from "./AppStepper";
import { AppTextField } from "./AppTextField";
import { ToastProvider, ToastSlot, useToast } from "./AppToast";

test("누를 수 없는 버튼은 이유를 함께 알리고 눌러도 실행되지 않는다", () => {
  const onClick = vi.fn();
  render(
    <AppButton disabledReason="바뀐 내용이 없어요" onClick={onClick}>
      저장하기
    </AppButton>,
  );

  const button = screen.getByRole("button", { name: "저장하기" });
  fireEvent.click(button);

  expect(button).toHaveAttribute("aria-disabled", "true");
  expect(button).toHaveAccessibleDescription("바뀐 내용이 없어요");
  expect(onClick).not.toHaveBeenCalled();
});

test("처리 중에는 다시 누를 수 없고 처리 중이라고 읽힌다", () => {
  const onClick = vi.fn();
  render(
    <AppButton loading onClick={onClick}>
      저장하기
    </AppButton>,
  );

  fireEvent.click(screen.getByRole("button"));

  expect(screen.getByRole("progressbar", { name: "저장하기 처리 중" })).toBeVisible();
  expect(onClick).not.toHaveBeenCalled();
});

test("칩은 골랐는지 읽힌다", () => {
  render(
    <AppChip selected onClick={() => {}}>
      여성
    </AppChip>,
  );
  expect(screen.getByRole("button", { name: "여성", pressed: true })).toBeVisible();
});

test("입력창은 이름표로 찾을 수 있고 오류가 도움말 자리에 나온다", () => {
  const props = { label: "닉네임", value: "가", onChange: () => {}, helper: "2~12자" };
  const { rerender } = render(<AppTextField {...props} />);
  const input = screen.getByLabelText("닉네임");
  expect(input).toHaveAccessibleDescription("2~12자");
  expect(input).not.toHaveAttribute("aria-invalid");

  rerender(<AppTextField {...props} error="이미 쓰는 닉네임이에요" />);
  expect(input).toHaveAccessibleDescription("이미 쓰는 닉네임이에요");
  expect(input).toBeInvalid();
});

test("쓸 수 없는 입력창", () => {
  render(<AppTextField label="닉네임" value="" onChange={() => {}} disabled />);
  expect(screen.getByLabelText("닉네임")).toBeDisabled();
});

test("토스트는 잠깐 보였다가 사라지고 화면 낭독기에 읽힌다", () => {
  vi.useFakeTimers();
  function Trigger() {
    const show = useToast();
    return <button onClick={() => show("저장했어요")}>알림</button>;
  }
  render(
    <ToastProvider>
      <Trigger />
      <ToastSlot />
    </ToastProvider>,
  );

  fireEvent.click(screen.getByRole("button"));
  expect(screen.getByRole("status")).toHaveTextContent("저장했어요");
  expect(screen.getAllByText("저장했어요")).toHaveLength(2);

  act(() => vi.advanceTimersByTime(4000));
  expect(screen.queryByText("저장했어요")).toBeNull();
  vi.useRealTimers();
});

test("인원은 최소와 최대에서 멈춘다", () => {
  const onChange = vi.fn();
  const props = { label: "C 급수", min: 0, max: 2, onChange };
  const { rerender } = render(<AppStepper {...props} value={0} />);
  fireEvent.click(screen.getByRole("button", { name: "C 급수 줄이기" }));
  expect(onChange).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole("button", { name: "C 급수 늘리기" }));
  expect(onChange).toHaveBeenLastCalledWith(1);
  rerender(<AppStepper {...props} value={2} />);
  onChange.mockClear();
  fireEvent.click(screen.getByRole("button", { name: "C 급수 늘리기" }));
  expect(onChange).not.toHaveBeenCalled();
});

test("고르는 칸은 이름표와 고른 값으로 읽힌다", () => {
  const { rerender } = render(<AppPickField label="시작" value={null} onClick={() => {}} />);
  expect(screen.getByRole("button", { name: "시작 고르기" })).toBeVisible();
  rerender(<AppPickField label="시작" value="14:00" onClick={() => {}} />);
  expect(screen.getByRole("button", { name: "시작 14:00" })).toBeVisible();
});
