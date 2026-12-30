// 요청을 실제 api로 그대로 넘긴다. api가 답하지 못할 때의 화면을 보기 위해
// `99`로 시작하는 모집 글 번호만 처음 한 번 500으로 답하고, 그다음부터 `99`를 뗀 글을 준다.
import { createServer } from "node:http";

const PORT = Number(process.env.API_PROXY_PORT ?? 18082);
const API = process.env.E2E_API_URL ?? "http://localhost:18081";

const failed = new Set();

createServer(async (request, response) => {
  if (request.url === "/") return response.end("ok");

  const flaky = /^\/api\/v1\/meetups\/99(\d+)$/.exec(request.url)?.[1];
  if (flaky && !failed.has(flaky)) {
    failed.add(flaky);
    response.writeHead(500, { "Content-Type": "application/json" });
    return response.end(JSON.stringify({ code: "INTERNAL_ERROR", message: "" }));
  }

  try {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const headers = { Accept: "application/json" };
    for (const name of ["authorization", "content-type"]) {
      if (request.headers[name]) headers[name] = request.headers[name];
    }
    const result = await fetch(API + (flaky ? `/api/v1/meetups/${flaky}` : request.url), {
      method: request.method,
      headers,
      body: chunks.length > 0 ? Buffer.concat(chunks) : undefined,
    });
    const type = result.headers.get("content-type");
    response.writeHead(result.status, type ? { "Content-Type": type } : {});
    response.end(Buffer.from(await result.arrayBuffer()));
  } catch {
    response.destroy();
  }
}).listen(PORT, "127.0.0.1", () => console.log(`api 중계: http://localhost:${PORT}`));
