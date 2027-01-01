import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeAll, beforeEach, expect, test, vi } from "vitest";
import { ApiError } from "@/lib/api-client";
import { useMeetupAction } from "./use-meetup-action";

const send = vi.fn<() => Promise<unknown>>();
const confirmDone = vi.fn<() => Promise<boolean>>();
const refresh = vi.fn(async () => {});
const results: string[] = [];

beforeAll(() => {
  HTMLDialogElement.prototype.showModal ??= function () {
    this.open = true;
  };
  HTMLDialogElement.prototype.close ??= function () {
    this.open = false;
  };
});
beforeEach(() => {
  send.mockReset();
  confirmDone.mockReset().mockResolvedValue(true);
  refresh.mockClear();
  results.length = 0;
});

function Page() {
  const action = useMeetupAction<"apply">(refresh);
  return (
    <>
      <button
        onClick={async () => {
          results.push(
            await action.act("apply", send, {
              failTitle: "신청하지 못했어요",
              doneCodes: ["DONE"],
              confirmDone,
            }),
          );
        }}
      >
        보내기
      </button>
      <p data-testid="acting">{action.acting}</p>
      <p data-testid="error">{action.error}</p>
      {action.notice}
    </>
  );
}

const press = () => fireEvent.click(screen.getByText("보내기"));

test("처리하는 동안에는 다시 보내지 않는다", async () => {
  let finish = () => {};
  send.mockReturnValue(new Promise((resolve) => (finish = () => resolve(null))));
  render(<Page />);
  press();
  press();
  expect(send).toHaveBeenCalledTimes(1);
  await act(async () => finish());
  await waitFor(() => expect(results).toContain("done"));
  expect(refresh).toHaveBeenCalledTimes(1);
  expect(screen.getByTestId("acting")).toBeEmptyDOMElement();
});

test("답을 놓친 뒤 이미 처리됐다고 하면 성공으로 본다", async () => {
  send.mockRejectedValueOnce(new ApiError(0, "NETWORK", "연결 오류"));
  send.mockRejectedValueOnce(new ApiError(409, "DONE", "이미 신청했어요"));
  render(<Page />);
  press();
  await waitFor(() => expect(screen.getByTestId("error")).toHaveTextContent("연결 오류"));
  expect(refresh).not.toHaveBeenCalled();
  press();
  await waitFor(() => expect(results).toEqual(["failed", "done"]));
  expect(screen.getByTestId("error")).toBeEmptyDOMElement();
});

test("처음부터 이미 처리됐다고 하거나 상황이 바뀌었으면 이유를 알리고 새로 읽는다", async () => {
  send.mockRejectedValue(new ApiError(409, "DONE", "이미 신청했어요"));
  render(<Page />);
  press();
  await screen.findByText("신청하지 못했어요");
  expect(screen.getByText("이미 신청했어요")).toBeInTheDocument();
  expect(confirmDone).not.toHaveBeenCalled();
  expect(refresh).toHaveBeenCalledTimes(1);
  expect(results).toEqual([]);
  fireEvent.click(screen.getByText("확인했어요"));
  await waitFor(() => expect(results).toEqual(["refused"]));
});

test("잠깐 처리하지 못했으면 그 자리에서 다시 누를 수 있다", async () => {
  send.mockRejectedValueOnce(new ApiError(503, "SERVICE_BUSY", "잠시 후 다시 시도해 주세요"));
  send.mockResolvedValueOnce(null);
  render(<Page />);
  press();
  await waitFor(() => expect(screen.getByTestId("error")).toHaveTextContent("잠시 후"));
  press();
  await waitFor(() => expect(results).toEqual(["failed", "done"]));
});

test("답을 놓친 요청이 처리됐는지 확인하지 못하면 다시 누를 수 있고, 처리되지 않았으면 이유를 알린다", async () => {
  send.mockRejectedValueOnce(new ApiError(0, "NETWORK", "연결 오류"));
  send.mockRejectedValue(new ApiError(409, "DONE", "이미 처리한 신청이에요"));
  confirmDone.mockRejectedValueOnce(new ApiError(0, "NETWORK", "확인 오류"));
  confirmDone.mockResolvedValueOnce(false);
  render(<Page />);
  press();
  await waitFor(() => expect(results).toEqual(["failed"]));
  press();
  await waitFor(() => expect(screen.getByTestId("error")).toHaveTextContent("확인 오류"));
  expect(refresh).not.toHaveBeenCalled();
  press();
  await screen.findByText("신청하지 못했어요");
  fireEvent.click(screen.getByText("확인했어요"));
  await waitFor(() => expect(results).toEqual(["failed", "failed", "refused"]));
});
