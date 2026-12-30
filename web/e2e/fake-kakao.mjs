// 브라우저 테스트용 가짜 카카오. 로그인 페이지, 토큰 발급, 토큰 확인을 흉내 낸다.
// 테스트에서만 켜며 제품 코드에는 들어가지 않는다.
import { randomUUID } from "node:crypto";
import { createServer } from "node:http";

const PORT = Number(process.env.FAKE_KAKAO_PORT ?? 18080);
const APP_ID = 1716564;
const CLIENT_ID = "fake-rest-api-key";
const CLIENT_SECRET = "fake-client-secret";
const REDIRECT_URI = "http://localhost:3100/api/auth/kakao/callback";

/** 일회용 코드와 카카오 회원 번호. */
const codes = new Map();

const escape = (text) =>
  text.replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);

createServer(async (request, response) => {
  const url = new URL(request.url, `http://localhost:${PORT}`);
  const query = url.searchParams;
  const json = (status, body) => {
    response.writeHead(status, { "Content-Type": "application/json" });
    response.end(JSON.stringify(body));
  };
  const redirect = (params) => {
    response.writeHead(302, {
      Location: `${REDIRECT_URI}?${new URLSearchParams({ ...params, state: query.get("state") })}`,
    });
    response.end();
  };

  switch (url.pathname) {
    case "/":
      return json(200, { ok: true });

    case "/oauth/authorize": {
      if (query.get("client_id") !== CLIENT_ID || query.get("redirect_uri") !== REDIRECT_URI) {
        return json(400, { error_code: "KOE006" });
      }
      response.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
      return response.end(`<!doctype html><html lang="ko"><title>가짜 카카오</title>
        <form action="/login">
          <input type="hidden" name="state" value="${escape(query.get("state") ?? "")}">
          <label>회원 번호 <input name="id"></label>
          <button>로그인</button><button name="cancel" value="1">취소</button>
        </form></html>`);
    }

    case "/login": {
      if (query.has("cancel")) {
        return redirect({ error: "access_denied", error_description: "User denied access" });
      }
      const code = randomUUID();
      codes.set(code, query.get("id"));
      return redirect({ code });
    }

    case "/oauth/token": {
      let text = "";
      for await (const chunk of request) text += chunk;
      const body = new URLSearchParams(text);
      const id = codes.get(body.get("code"));
      codes.delete(body.get("code"));
      const valid =
        request.method === "POST" &&
        body.get("grant_type") === "authorization_code" &&
        body.get("client_id") === CLIENT_ID &&
        body.get("client_secret") === CLIENT_SECRET &&
        body.get("redirect_uri") === REDIRECT_URI;
      if (!valid || !id) return json(400, { error: "invalid_grant", error_code: "KOE320" });
      return json(200, { token_type: "bearer", access_token: `fake-${id}`, expires_in: 3600 });
    }

    case "/v1/user/access_token_info": {
      const id = /^Bearer fake-(\d+)$/.exec(request.headers.authorization ?? "")?.[1];
      return id
        ? json(200, { id: Number(id), app_id: APP_ID, expires_in: 3600 })
        : json(401, { code: -401, msg: "invalid token" });
    }

    default:
      return json(404, {});
  }
}).listen(PORT, "127.0.0.1", () => console.log(`가짜 카카오: http://localhost:${PORT}`));
