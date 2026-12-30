// 모집 글 api가 커밋되기 전까지 쓰는 가짜 응답. 모집 글의 상세와 목록만 흉내 내고 나머지는 실제 api로 넘긴다.
// 내용은 shared/api-spec/openapi.yaml의 MeetupDetail을 따른다.
import { createServer } from "node:http";

const PORT = Number(process.env.FAKE_MEETUPS_PORT ?? 18082);
const API = process.env.E2E_API_URL ?? "http://localhost:18081";

const slot = (slotId, minSkillLevel, maxSkillLevel, capacity, seatsLeft) => ({
  slotId,
  minSkillLevel,
  maxSkillLevel,
  capacity,
  takenCount: capacity - seatsLeft,
  seatsLeft,
  forMe: null,
  myLevelInRange: null,
});

const OPEN = {
  meetupId: 1,
  type: "PERSONAL",
  status: "OPEN",
  startAt: "2066-01-06T10:00:00Z",
  endAt: "2066-01-06T13:00:00Z",
  area: { code: "11380", name: "은평구", sido: "서울특별시" },
  placeName: "은평다목적체육관",
  slots: [slot(1, "BEGINNER", "D", 2, 0), slot(2, "C", "B", 4, 2)],
  composition: [
    { skillLevel: "C", count: 3 },
    { skillLevel: "B", count: 1 },
  ],
  beginnerWelcome: true,
  beginnerSeatsLeft: 0,
  forMe: null,
  genderCondition: "ANY",
  matchTypes: ["MIXED_DOUBLES"],
  feeWon: 12000,
  description: "셔틀콕은 준비해 둘게요.\n실내화를 꼭 챙겨 주세요.",
  myEligibility: { applicable: false, reason: "NOT_LOGGED_IN" },
  createdAt: "2026-12-30T01:00:00Z",
  // 비회원 응답에는 없어야 하는 값. 섞여 와도 화면과 HTML에 나오지 않는지 본다.
  host: { nickname: "숨길주최자", skillLevel: "A" },
  applicants: [{ nickname: "숨길신청자" }],
};

const MEETUPS = {
  1: OPEN,
  2: {
    ...OPEN,
    meetupId: 2,
    status: "CLOSED",
    startAt: "2066-01-06T13:00:00Z",
    endAt: "2066-01-06T16:00:00Z",
    feeWon: null,
    description: null,
  },
  3: {
    ...OPEN,
    meetupId: 3,
    status: "CANCELED",
    feeWon: 0,
    slots: OPEN.slots.map((item) => ({ ...item, takenCount: 0, seatsLeft: 0 })),
    composition: [],
  },
  // 사람과 빈자리가 많고 긴 글자가 있는 글
  4: {
    ...OPEN,
    meetupId: 4,
    area: { code: "41281", name: "덕양구", sido: "경기도 고양시" },
    slots: [slot(1, "BEGINNER", "D", 20, 12), slot(2, "C", "S", 20, 11)],
    composition: ["BEGINNER", "D", "C", "B", "A", "S"].map((skillLevel) => ({
      skillLevel,
      count: 7,
    })),
    matchTypes: ["MENS_DOUBLES", "WOMENS_DOUBLES", "MIXED_DOUBLES", "SINGLES"],
    description: "https://example.com/" + "a".repeat(200),
  },
};

/** 시작 시각이 지났는데 아직 마감으로 바뀌지 않은 글. */
MEETUPS[5] = { ...OPEN, meetupId: 5, startAt: "2026-01-07T10:00:00Z", endAt: "2026-01-07T13:00:00Z" };

/** 처음 한 번은 실패하는 번호. */
const failed = new Set();

createServer(async (request, response) => {
  const json = (status, body) => {
    response.writeHead(status, { "Content-Type": "application/json" });
    response.end(JSON.stringify(body));
  };
  if (request.url === "/") return json(200, { ok: true });

  const id = /^\/api\/v1\/meetups\/(\d+)$/.exec(request.url)?.[1];
  if (id) {
    // 공유 페이지는 토큰을 보내지 않는다.
    if (request.headers.authorization) return json(400, { code: "INVALID_REQUEST", message: "" });
    if (id.startsWith("99") && !failed.has(id)) {
      failed.add(id);
      return json(500, { code: "INTERNAL_ERROR", message: "" });
    }
    const meetup = MEETUPS[id.startsWith("99") ? 1 : id];
    return meetup
      ? json(200, meetup)
      : json(404, { code: "MEETUP_NOT_FOUND", message: "모집 글을 찾을 수 없어요" });
  }

  const list = new URL(request.url, "http://localhost");
  if (request.method === "GET" && list.pathname === "/api/v1/meetups") {
    return list.searchParams.get("cursor") === "next"
      ? json(200, { items: [MEETUPS[4], MEETUPS[5]], nextCursor: null })
      : json(200, { items: [MEETUPS[1], MEETUPS[2]], nextCursor: "next" });
  }

  try {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const headers = { Accept: "application/json" };
    for (const name of ["authorization", "content-type"]) {
      if (request.headers[name]) headers[name] = request.headers[name];
    }
    const result = await fetch(API + request.url, {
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
}).listen(PORT, "127.0.0.1", () => console.log(`가짜 모집 글: http://localhost:${PORT}`));
