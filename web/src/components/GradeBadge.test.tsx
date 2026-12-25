import { render, screen } from "@testing-library/react";
import { expect, test } from "vitest";
import { GradeBadge } from "./GradeBadge";

test("초심은 `초`로 보이고 `초심`으로 읽힌다", () => {
  render(<GradeBadge grade="beginner" />);

  expect(screen.getByRole("img", { name: "초심" })).toHaveTextContent(/^초$/);
});

test("나머지 급수는 글자 그대로 보인다", () => {
  render(<GradeBadge grade="b" />);

  expect(screen.getByRole("img", { name: "B" })).toHaveTextContent(/^B$/);
});
