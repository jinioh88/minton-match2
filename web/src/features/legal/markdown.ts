export type Inline =
  | { kind: "text" | "bold" | "code"; text: string }
  | { kind: "link"; text: string; href: string };

export type Block =
  | { kind: "h1" | "h2" | "h3" | "p"; content: Inline[] }
  | { kind: "ul"; items: Inline[][] }
  | { kind: "ol"; start: number; items: Inline[][] }
  | { kind: "table"; head: Inline[][]; rows: Inline[][][] };

/** 원본끼리의 링크를 웹 주소로 바꾼다. */
const PAGES: Record<string, string> = {
  "terms-of-service.md": "/terms",
  "privacy-policy.md": "/privacy",
};

const INLINE = /\*\*(.+?)\*\*|`(.+?)`|\[(.+?)\]\((.+?)\)/g;
const HEADINGS = { "#": "h1", "##": "h2", "###": "h3" } as const;

function fail(line: string): never {
  throw new Error(`약관 원본에 화면이 모르는 문법이 있다: ${line}`);
}

function inline(source: string): Inline[] {
  const result: Inline[] = [];
  const text = (value: string) => {
    if (/\*\*|`|\]\(|<\w/.test(value)) fail(source);
    if (value !== "") result.push({ kind: "text", text: value });
  };
  let last = 0;
  for (const match of source.matchAll(INLINE)) {
    const [all, bold, code, label, target] = match;
    text(source.slice(last, match.index));
    last = match.index + all.length;
    if (bold !== undefined) result.push({ kind: "bold", text: bold });
    else if (code !== undefined) result.push({ kind: "code", text: code });
    else {
      const href = target.startsWith("https://") ? target : PAGES[target];
      if (!href) fail(source);
      result.push({ kind: "link", text: label, href });
    }
  }
  text(source.slice(last));
  return result;
}

const cells = (line: string) =>
  line
    .replace(/^\||\|$/g, "")
    .split("|")
    .map((cell) => inline(cell.trim()));

/**
 * 약관 원본(`docs/product/legal`)에 쓰는 문법만 읽는다.
 * 모르는 문법이 있으면 내용이 빠진 채 나가지 않도록 실패한다.
 * 맨 위의 인용문은 내부에서 보는 초안 안내라 담지 않는다.
 */
export function parse(source: string): Block[] {
  const blocks: Block[] = [];
  for (const chunk of source.trim().split(/\n\s*\n/)) {
    const lines = chunk.split("\n").map((line) => line.trimEnd());
    const [first] = lines;
    const every = (pattern: RegExp) => lines.every((line) => pattern.test(line));

    const heading = /^(#{1,3}) (.+)$/.exec(first);
    if (heading && lines.length === 1) {
      const kind = HEADINGS[heading[1] as keyof typeof HEADINGS];
      blocks.push({ kind, content: inline(heading[2]) });
    } else if (every(/^> /) && isDraftNotice(first)) {
      continue;
    } else if (every(/^- /)) {
      blocks.push({ kind: "ul", items: lines.map((line) => inline(line.slice(2))) });
    } else if (every(/^\d+\. /)) {
      const items = lines.map((line) => inline(line.replace(/^\d+\. /, "")));
      blocks.push({ kind: "ol", start: parseInt(first, 10), items });
    } else if (every(/^\|.*\|$/) && /^\|[-:| ]+\|$/.test(lines[1] ?? "")) {
      const [head, , ...rows] = lines.map((line, index) => (index === 1 ? [] : cells(line)));
      if (rows.some((row) => row.length !== head.length)) fail(first);
      blocks.push({ kind: "table", head, rows });
    } else if (lines.some((line) => /^(#|>|\||\s|[-*+] |\d+[.)] |```|---)/.test(line))) {
      fail(chunk);
    } else {
      blocks.push({ kind: "p", content: inline(lines.join(" ")) });
    }
  }
  return blocks;
}

const isDraftNotice = (line: string) => line.startsWith("> **초안");

/** 정하지 않은 값(【 】)이나 초안 안내가 남아 있는지. */
export const isDraft = (source: string) =>
  source.includes("【") || source.split("\n").some(isDraftNotice);
