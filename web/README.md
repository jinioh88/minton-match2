# web

모집 글 공유 페이지, 초대 페이지, 약관과 안내, 관리자 화면을 만드는 웹 프로젝트입니다. Next.js 16과 TypeScript를 씁니다.

## 준비

Node.js 24가 필요합니다. 아래 명령은 모두 `web/`에서 실행합니다. 디자인 값을 `../shared/design-tokens/`에서 불러오므로 저장소 전체를 받아야 합니다.

```bash
npm ci
```

ESLint 10을 아직 공식 지원하지 않는 플러그인이 있어 `ERESOLVE` 경고가 나올 수 있습니다. 설치와 검사는 정상으로 동작합니다.

## 실행

```bash
npm run dev      # 개발 서버. http://localhost:3000
npm run build    # 배포용 빌드
npm start        # 빌드한 결과 실행
```

## 검사와 테스트

```bash
npm run lint         # 코드 검사
npm run typecheck    # 타입 검사
npm test             # 함수와 컴포넌트 테스트 (Vitest)

npx playwright install chromium webkit   # 처음 한 번
npm run test:e2e     # 브라우저 테스트 (Playwright). 빌드와 서버 실행까지 자동
```

브라우저 테스트는 3100번 포트를 씁니다.

## 디자인 값

색상, 글꼴, 간격은 `../shared/design-tokens/dist/tokens.css`의 변수를 씁니다. 코드에 값을 따로 적지 않습니다.
