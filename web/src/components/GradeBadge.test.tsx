import { render, screen } from "@testing-library/react";
import { expect, test } from "vitest";
import { GradeBadge } from "./GradeBadge";

test("초심은 `초`로 보이고 `초심`으로 읽힌다", () => {
  render(<GradeBadge grade="beginner" />);

  expect(screen.getByRole("img", { name: "초심" })).toHaveTextContent(/^초$/);
});

test.each([
  ["d", "D"],
  ["c", "C"],
  ["b", "B"],
  ["a", "A"],
  ["s", "S"],
] as const)("급수 %s는 글자 그대로 %s로 보인다", (grade, label) => {
  render(<GradeBadge grade={grade} />);

  expect(screen.getByRole("img", { name: label }).textContent).toBe(label);
});
