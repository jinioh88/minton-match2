import { config } from "@/server/config";
import { listOpenMeetupIds } from "@/server/meetup";

export const dynamic = "force-dynamic";

/** 모집 중인 글의 주소. 글을 찾을 화면이 없어도 검색 엔진이 알 수 있게 한다. */
export async function GET() {
  const ids = await listOpenMeetupIds();
  // 빈 목록을 주면 글이 모두 없어진 것으로 보일 수 있다.
  if (ids === null) return new Response(null, { status: 503, headers: { "Retry-After": "600" } });
  const urls = ids.map((id) => `<url><loc>${config().siteUrl}/m/${id}</loc></url>\n`).join("");
  return new Response(
    `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls}</urlset>\n`,
    {
      headers: {
        "Content-Type": "application/xml; charset=utf-8",
        // 목록을 끝까지 읽으므로 배포한 곳에서는 10분 동안 다시 쓴다.
        "Cache-Control": "public, max-age=0, s-maxage=600",
      },
    },
  );
}
