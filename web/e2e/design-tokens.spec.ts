import { readFileSync } from "node:fs";
import path from "node:path";
import { expect, test } from "@playwright/test";

const css = readFileSync(
  path.join(__dirname, "../../shared/design-tokens/dist/tokens.css"),
  "utf8",
);
const tokens = new Map(
  [...css.matchAll(/^\s*(--[\w-]+):\s*(.+);$/gm)].map((m) => [m[1], m[2]]),
);

function hexToRgb(hex: string) {
  const [r, g, b, a = 255] = hex
    .slice(1)
    .match(/../g)!
    .map((part) => parseInt(part, 16));
  return { r, g, b, a: a / 255 };
}

test.beforeEach(async ({ page }) => {
  await page.goto("/design-tokens");
});

test("브라우저 제목에 서비스 이름이 보인다", async ({ page }) => {
  await expect(page).toHaveTitle("민턴트립");
});

test("화면의 색상, 글꼴, 간격이 tokens.css와 같다", async ({ page }) => {
  const shown = await page.locator("[data-token]").evaluateAll((elements) =>
    elements.map((element) => {
      const style = getComputedStyle(element);
      return {
        token: element.getAttribute("data-token")!,
        background: style.backgroundColor,
        width: style.width,
        fontSize: parseFloat(style.fontSize),
        fontWeight: style.fontWeight,
      };
    }),
  );
  const names = shown.map(({ token }) => token);

  // 화면에 빠진 값이 없는지 확인한다.
  const expectedNames = [...tokens.keys()].filter(
    (name) => /^--(color|font|space)-/.test(name) && name !== "--font-family",
  );
  expect(names.toSorted()).toEqual(expectedNames.toSorted());

  for (const item of shown) {
    const value = tokens.get(item.token)!;
    if (item.token.startsWith("--color-")) {
      const { r, g, b, a } = hexToRgb(value);
      const [sr, sg, sb, sa = 1] = item.background.match(/[\d.]+/g)!.map(Number);
      expect([sr, sg, sb], item.token).toEqual([r, g, b]);
      expect(sa, item.token).toBeCloseTo(a, 2);
    } else if (item.token.startsWith("--space-")) {
      expect(item.width, item.token).toBe(value);
    } else {
      const [, weight, rem] = value.match(/^(\d+) ([\d.]+)rem/)!;
      expect(item.fontWeight, item.token).toBe(weight);
      expect(item.fontSize, item.token).toBeCloseTo(Number(rem) * 16, 2);
    }
  }
});

test("급수의 색이 tokens.css와 같다", async ({ page }) => {
  const labels = { s: "S", a: "A", b: "B", c: "C", d: "D", beginner: "초심" };

  // tokens.css에 급수가 늘거나 줄면 화면도 맞추도록 확인한다.
  const tokenGrades = [...tokens.keys()]
    .map((name) => name.match(/^--grade-(\w+)$/)?.[1])
    .filter((grade) => grade !== undefined);
  expect(tokenGrades.toSorted()).toEqual(Object.keys(labels).toSorted());

  for (const [grade, label] of Object.entries(labels)) {
    const badge = page.getByRole("img", { name: label, exact: true });
    const background = hexToRgb(tokens.get(`--grade-${grade}`)!);
    const text = hexToRgb(tokens.get(`--grade-${grade}-text`)!);
    await expect(badge).toHaveCSS(
      "background-color",
      `rgb(${background.r}, ${background.g}, ${background.b})`,
    );
    await expect(badge).toHaveCSS("color", `rgb(${text.r}, ${text.g}, ${text.b})`);
  }
});

test("Pretendard 글꼴을 내려받아 쓴다", async ({ page }) => {
  const loaded = await page.evaluate(async () => {
    await document.fonts.ready;
    return [...document.fonts].some(
      (font) =>
        font.family.includes("Pretendard Variable") && font.status === "loaded",
    );
  });
  expect(loaded).toBe(true);
});

test("좁은 휴대전화에서도 가로로 넘치지 않는다", async ({ page }) => {
  const width = 320;
  await page.setViewportSize({ width, height: 640 });
  // 모바일 Chromium은 내용이 넘치면 innerWidth도 늘어나므로 정한 너비와 비교한다.
  const contentWidth = await page.evaluate(
    () => document.documentElement.scrollWidth,
  );
  expect(contentWidth).toBeLessThanOrEqual(width);
});
