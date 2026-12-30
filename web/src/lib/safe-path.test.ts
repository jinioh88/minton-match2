import { expect, test } from "vitest";
import { safePath, withFrom } from "./safe-path";

test.each(["/me", "/my-meetups?tab=past", "/m/12#info"])("사이트 안의 주소 %s는 그대로 쓴다", (path) => {
  expect(safePath(path)).toBe(path);
});

test.each([
  undefined,
  ["/me", "/chat"],
  "",
  "me",
  "https://evil.example",
  "//evil.example",
  "/\\evil.example",
  "/\t/evil.example",
  "/.//evil.example",
  "javascript:alert(1)",
  "/api/auth/kakao",
  "/login?from=/me",
  "/signup/terms",
])("다른 사이트나 로그인 화면(%j)으로는 돌아가지 않는다", (value) => {
  expect(safePath(value)).toBe("/");
});

test("돌아갈 주소를 붙인다", () => {
  expect(withFrom("/login", "/me")).toBe("/login?from=%2Fme");
  expect(withFrom("/login", "/")).toBe("/login");
});
