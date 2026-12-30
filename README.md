# 민턴트립

함께 칠 사람을 찾는 배드민턴 매칭 서비스입니다. 백엔드, 웹, 앱을 한 저장소에서 관리합니다. 폴더와 코드에서는 `minton-match`라는 이름을 씁니다.

> 현재 단계: 베타 개발 중. 백엔드는 Spring Boot, 웹은 Next.js, 앱은 Flutter를 사용합니다.

## 구조

| 경로 | 내용 |
|---|---|
| [docs/](docs/README.md) | 기획, 디자인, 아키텍처 문서 |
| [shared/](shared/README.md) | 여러 프로젝트가 함께 사용하는 파일 (백로그, API 명세, 디자인 토큰) |
| [api/](api/README.md) | 백엔드 |
| [web/](web/README.md) | 웹 |
| [app/](app/README.md) | 모바일 앱 |

## 실행 방법

각 프로젝트의 README를 봅니다: [백엔드](api/README.md), [웹](web/README.md), [앱](app/README.md)

## 개발 세션 실행 방법

백엔드, 웹, 앱을 각각 다른 터미널의 Claude Code 세션에서 개발합니다. 명령어는 모두 저장소 루트에서 실행합니다.

### 처음 시작할 때

| 세션 | 명령어 |
|---|---|
| 백엔드 | `cd api && claude -n minton-api --add-dir ../shared ../docs` |
| 웹 | `cd web && claude -n minton-web --add-dir ../shared ../docs` |
| 앱 | `cd app && claude -n minton-app --add-dir ../shared ../docs` |

- `-n`은 세션 이름입니다. 세션끼리 메시지를 보낼 때 이 이름을 쓰므로 바꾸지 않습니다.
- `--add-dir`은 공통 문서(`shared`, `docs`)를 사용할 수 있게 합니다.

### 이어서 할 때

각 프로젝트 폴더에서 실행하면 그 폴더의 마지막 대화가 이어집니다.

```bash
claude --continue --add-dir ../shared ../docs
```

이전 대화 중에서 고르려면 `--continue` 대신 `--resume`을 씁니다.

### 시작하기 전에

- 세션 규칙은 루트와 각 프로젝트의 `CLAUDE.md`에 있습니다. Git에서 제외한 파일이므로, 다른 컴퓨터에서는 직접 복사해야 합니다.
- 작업 순서는 [백로그 안내](shared/backlog/README.md), 이번 주 할 일은 [이번 주 범위](shared/backlog/this-week.md)를 봅니다.
