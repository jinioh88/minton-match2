# minton-match

배드민턴 매칭 서비스 모노레포 (api, web, app).

## 문서 위치

- 요구사항과 정책: `docs/product/`
- 백로그와 진행 상태: `shared/backlog/`
- 화면 흐름과 디자인 가이드: `docs/design/`
- 데이터 모델과 기술 결정: `docs/architecture/` (결정 기록은 `adr/`)

## 규칙

- 기능을 구현하기 전에 `docs/product/`의 관련 요구사항과 정책을 확인한다.
- 문서에 없는 정책은 추측해서 구현하지 않고 사용자에게 묻는다.
- 기획과 설계 문서는 `docs/`, 여러 세션이 함께 쓰는 파일은 `shared/`에 둔다.
- API는 `shared/api-spec/`의 명세를 기준으로 개발한다. 명세 변경은 공통 세션이 맡는다.
- 색상, 간격, 글꼴 값은 `shared/design-tokens/`를 기준으로 한다.
- 되돌리기 어려운 기술 결정은 `docs/architecture/adr/`에 기록한다.
- 문서는 한국어로 작성한다.

## 세션별 역할

| 세션 | 수정하는 곳 | 진행 상태 파일 |
|---|---|---|
| 공통 | `docs/`, `shared/`, 루트 파일 | 없음 |
| 백엔드 | `api/` | `shared/backlog/status/api.md` |
| 웹 | `web/` | `shared/backlog/status/web.md` |
| 앱 | `app/` | `shared/backlog/status/app.md` |

- 백엔드, 웹, 앱 세션은 자기 폴더와 자기 진행 상태 파일만 수정한다.
- 작업을 시작할 때 `shared/backlog/README.md`의 순서를 따른다.
- 요구사항, 스토리, API 명세, 디자인 토큰을 바꿔야 하면 직접 고치지 않고 자기 진행 상태 파일의 `공통 세션에 요청`에 적은 뒤 사용자에게 알린다.

## 현재 상태

아키텍처 초안 단계. `api`(Spring Boot, Java), `web`(Next.js), `app`(Flutter)에는 아직 코드가 없다.
