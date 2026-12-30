import "server-only";
import { readFileSync } from "node:fs";
import path from "node:path";
import { type Block, isDraft, parse } from "@/features/legal/markdown";
import { config } from "./config";

/** 공통 문서 폴더의 원본. 빌드할 때 한 번 읽는다. */
const FOLDER = path.join(process.cwd(), "../docs/product/legal");

/** 정하지 않은 값이 남은 문서는 내 컴퓨터에서만 볼 수 있다. */
const canPreview = () =>
  !process.env.VERCEL && new URL(config().siteUrl).hostname === "localhost";

export function legalDocument(name: "terms-of-service" | "privacy-policy"): {
  blocks: Block[] | null;
  draft: boolean;
} {
  const source = readFileSync(path.join(/* turbopackIgnore: true */ FOLDER, `${name}.md`), "utf8");
  const blocks = parse(source);
  const draft = isDraft(source);
  return { blocks: draft && !canPreview() ? null : blocks, draft };
}
