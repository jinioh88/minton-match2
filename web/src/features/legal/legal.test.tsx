import { readFileSync } from "node:fs";
import { render, screen } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { legalDocument } from "@/server/legal";
import { LegalDocument } from "./LegalDocument";
import { isDraft, parse } from "./markdown";

const NAMES = ["terms-of-service", "privacy-policy"] as const;
const sourceOf = (name: string) => readFileSync(`../docs/product/legal/${name}.md`, "utf8");

afterEach(() => vi.unstubAllEnvs());

test.each(NAMES)("%s의 내용이 빠짐없이 나온다", (name) => {
  const { container } = render(<LegalDocument title="문서" {...legalDocument(name)} draft={false} />);
  const letters = (text: string) => text.replace(/\s/g, "");
  const expected = sourceOf(name)
    .split("\n")
    .filter((line) => !/^(# |> |\|[-| ]+\|$)/.test(line))
    .map((line) => line.replace(/^(#+|-|\d+\.) /, "").replace(/\]\(.*?\)/g, ""))
    .join("")
    .replace(/[|*`[\]]/g, "");
  expect(letters(container.querySelector("main")!.textContent!)).toBe(letters(expected));
});

test("약관의 링크는 웹 주소로 열리고 내부 문서로 가는 링크는 없다", () => {
  render(<LegalDocument title="이용약관" {...legalDocument("terms-of-service")} />);
  const links = screen.getAllByRole("link").map((link) => link.getAttribute("href"));
  expect(links).toContain("/privacy");
  expect(links.join()).not.toContain(".md");
});

test("정하지 않은 값이 남은 문서는 내 컴퓨터에서만 보인다", () => {
  const draft = NAMES.filter((name) => isDraft(sourceOf(name)));
  for (const name of draft) expect(legalDocument(name).blocks).not.toBeNull();

  vi.stubEnv("SITE_URL", "https://example.com");
  for (const name of draft) expect(legalDocument(name).blocks).toBeNull();

  // 배포한 곳에 주소 설정을 빠뜨려도 나가지 않는다.
  vi.stubEnv("SITE_URL", "");
  vi.stubEnv("VERCEL", "1");
  for (const name of draft) expect(legalDocument(name).blocks).toBeNull();
});

test("빈칸이나 초안 안내가 있으면 초안이다", () => {
  expect(isDraft("- 시행일: 【시행일】")).toBe(true);
  expect(isDraft("# 제목\n\n> **초안이며** 시행 전")).toBe(true);
  expect(isDraft("# 제목\n\n- 시행일: 2027-02-01")).toBe(false);
});

test("공개할 수 없으면 본문 없이 준비 중이라고 알린다", () => {
  render(<LegalDocument title="이용약관" blocks={null} draft />);
  expect(screen.getByRole("main")).toHaveTextContent(/^준비하고 있어요$/);
});

test("모르는 문법이나 링크가 있으면 실패한다", () => {
  for (const source of [
    "![그림](a.png)",
    "[안내](README.md)",
    "- 하나\n  - 안쪽",
    "> 인용",
    "#### 제목",
    "본문\n- 목록",
    "<b>굵게</b>",
    "| 가 | 나 |\n|---|---|\n| 하나 |",
  ]) {
    expect(() => parse(source), source).toThrow();
  }
});
