import { config } from "@/server/config";

export const dynamic = "force-dynamic";

/**
 * 검색에서 뺄 화면은 여기서 막지 않고 noindex로 뺀다.
 * 막으면 검색 엔진이 noindex를 읽지 못해 주소가 남을 수 있다.
 */
export function GET() {
  return new Response(
    `User-agent: *\nAllow: /\nDisallow: /api/\n\nSitemap: ${config().siteUrl}/sitemap.xml\n`,
    { headers: { "Content-Type": "text/plain; charset=utf-8" } },
  );
}
