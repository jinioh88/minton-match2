# web

이용자용 웹앱과 모집 글 공유 페이지, 관리자 화면을 만드는 웹 프로젝트입니다. 지금은 카카오 가입과 로그인, 프로필, 모임 찾기(`/`), 모임 열기(`/meetups/new`), 모집 글 상세이자 공유 페이지(`/m/{번호}`), 신청과 모임 관리(`/m/{번호}/apply`, `/m/{번호}/manage`), 내 모임(`/my-meetups`), 약관(`/terms`, `/privacy`)까지 됩니다. Next.js 16과 TypeScript를 씁니다.

## 준비

Node.js 24가 필요합니다. 아래 명령은 모두 `web/`에서 실행합니다. 디자인 값을 `../shared/design-tokens/`에서 불러오므로 저장소 전체를 받아야 합니다.

```bash
npm ci
```

ESLint 10을 아직 공식 지원하지 않는 플러그인이 있어 `ERESOLVE` 경고가 나올 수 있습니다. 설치와 검사는 정상으로 동작합니다.

## 실행

로그인하려면 api 서버와 카카오 키가 필요합니다. api는 [api/README.md](../api/README.md)대로 켜고, 키는 설정 파일에 넣습니다. 설정 항목의 설명은 `.env.example`에 있습니다.

```bash
cp .env.example .env.local   # 처음 한 번. 이미 있으면 덮어쓰지 마세요
npm run dev      # 개발 서버. http://localhost:3000
npm run build    # 배포용 빌드
npm start        # 빌드한 결과 실행
```

키가 없으면 로그인 버튼이 `준비 중`으로 보입니다. 주소는 `127.0.0.1`이 아니라 `localhost`로 여세요. 카카오에 등록한 주소와 같아야 합니다.

## 검사와 테스트

```bash
npm run lint         # 코드 검사
npm run typecheck    # 타입 검사
npm test             # 함수와 컴포넌트 테스트 (Vitest)
```

브라우저 테스트(Playwright)는 가짜 카카오와 실제 api에 연결합니다. Docker와 JDK 25가 필요합니다.

```bash
npx playwright install chromium webkit   # 처음 한 번
npm run test:e2e:api   # 터미널 하나에서 켜 둡니다. "Started MatchApiApplication"이 나오면 준비된 것입니다
npm run test:e2e       # 다른 터미널에서 실행합니다. 웹 빌드와 가짜 카카오는 자동으로 켜고 끕니다
```

- `test:e2e:api`는 **커밋된** api 코드를 임시 폴더에 복사해 빈 DB로 띄웁니다. 개발 중인 8080 서버와 데이터는 건드리지 않습니다. `Ctrl+C`로 끄면 DB도 지워집니다.
- 쓰는 포트: 웹 3100, 가짜 카카오 18080, api 중계 18082, api 18081, DB 13306
- 3100, 18080, 18082의 서버를 직접 켜 두었다면 `E2E_REUSE=1`로 그대로 쓸 수 있습니다.

## 구조

브라우저는 웹 서버의 `/api/*`만 부르고, 웹 서버가 쿠키의 토큰으로 api를 부릅니다. 토큰은 스크립트가 읽을 수 없습니다.

| 폴더 | 내용 |
|---|---|
| `src/app/` | 주소별 화면과 웹 서버의 API |
| `src/features/` | 기능별 화면과 상태 |
| `src/components/` | 디자인 시스템 컴포넌트 |
| `src/lib/` | 브라우저에서 쓰는 함수. 토큰 갱신의 차례는 `api-client.ts`가 정합니다 |
| `src/server/` | 웹 서버에서만 쓰는 함수. 키와 토큰을 다룹니다 |

모든 화면은 기본으로 검색 엔진에 나오지 않습니다(`src/app/layout.tsx`). 검색에 나올 화면만 `robots`를 따로 엽니다.

약관은 [docs/product/legal/](../docs/product/legal/)의 원본을 빌드할 때 읽습니다. 정하지 않은 값(【 】)이 남아 있으면 배포한 곳에서는 `준비하고 있어요`만 나오고, 내 컴퓨터에서는 초안으로 보입니다.

디자인 값을 한눈에 보려면 `/design-tokens`를 엽니다.

## 디자인 값

색상, 글꼴, 간격은 `../shared/design-tokens/dist/tokens.css`의 변수를 씁니다. 코드에 값을 따로 적지 않습니다.
