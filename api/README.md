# api (match-api)

민턴트립 백엔드. 앱과 웹이 함께 쓰는 API다.

| 항목 | 값 |
|---|---|
| Java | 25 (Gradle 툴체인이 맞춘다) |
| Spring Boot | 4.2.1 |
| 데이터베이스 | MySQL 8.4 (운영 RDS와 같은 주 버전) |
| 빌드 | Gradle 래퍼 (`./gradlew`) |

스키마는 JPA `ddl-auto`로 만든다. 마이그레이션 도구는 쓰지 않는다. 아래 [스키마 바꾸기](#스키마-바꾸기)를 함께 본다.

## 준비

Docker Desktop이 켜져 있어야 한다. 로컬 실행과 테스트 모두 컨테이너로 MySQL을 띄운다.

## 로컬 실행

```bash
./gradlew bootRun --args='--spring.profiles.active=local'
```

`compose.yaml`의 MySQL이 함께 뜨고, 접속 정보는 Spring Boot가 Compose에서 읽어 넣는다. 따로 환경 변수를 넣지 않아도 된다.

세 세션이 같은 폴더를 쓰므로 **다른 세션이 이미 8080에 서버를 띄워 두었을 수 있다.** 띄우기 전에 확인한다.

```bash
lsof -nP -iTCP:8080 -sTCP:LISTEN
```

이미 떠 있으면 그 서버에 그대로 요청하면 된다. `pkill -f MatchApiApplication`처럼 한꺼번에 죽이는
명령은 남의 서버까지 내린다. 포트를 달리 쓰려면 `--server.port=8081`을 붙인다.

확인:

```bash
curl http://localhost:8080/actuator/health   # {"status":"UP"}
open http://localhost:8080/swagger-ui.html
```

데이터베이스에 직접 붙을 때:

```
host=localhost port=3306 database=minton user=minton password=local-only
```

이 값은 로컬 전용이라 비밀 값이 아니다. 운영 값은 아래 환경 변수로 받는다.

컨테이너를 내리려면:

```bash
docker compose down
```

## 스키마 바꾸기

`ddl-auto=update`는 **테이블과 컬럼을 더하기만 한다.** 이미 있는 것을 바꾸거나 지우지 않는다.
특히 걸리는 것이 열거형 컬럼이다.

MySQL에서 Hibernate는 `@Enumerated(STRING)` 컬럼을 네이티브 `enum`으로 만든다.

```sql
`skill_level` enum('A','B','BEGINNER','C','D')
```

여기에 enum 값을 더해도 `update`는 컬럼을 고치지 않는다. 그래서 **코드에는 새 값이 있는데 저장하면 실패한다.**

```
ERROR 1265 (01000): Data truncated for column 'skill_level' at row 1
```

테스트는 테이블을 새로 만들어(`create-drop`) 이 문제가 드러나지 않으므로, 테스트가 통과한다고 안심하면 안 된다.
2026-12-29에 급수 `S`를 더하면서 실제로 겪었고, MySQL로 옮긴 뒤 같은 일이 되풀이되는 것도 확인했다.

### 바꾸는 방법

로컬은 컨테이너를 내렸다 올리면 된다. `compose.yaml`에 볼륨이 없어 데이터가 남지 않는다.

```bash
docker compose down && docker compose up -d
```

**운영은 백업한 뒤 직접 SQL을 실행한다**([ADR 0004](../docs/architecture/adr/0004-database.md)).
급수 `S`를 더할 때 쓴 SQL이다. 로컬에서 확인했다.

```sql
ALTER TABLE member MODIFY skill_level enum('BEGINNER','D','C','B','A','S') DEFAULT NULL;
```

### 미리 확인하는 법

배포 전에 컬럼을 들여다본다.

```bash
docker compose exec -T mysql mysql -u minton -plocal-only minton -e "show create table member\G"
```

### 대소문자를 구분하지 않는다

기본 콜레이션이 `utf8mb4_0900_ai_ci`라 문자열 비교에서 대소문자와 악센트를 무시한다.
**닉네임 `Shuttle`과 `shuttle`은 같은 닉네임이다.** 사칭을 막아 주므로 그대로 둔다.
구분이 필요한 컬럼이 생기면 그 컬럼만 `utf8mb4_0900_as_cs`로 지정한다.

## 환경 변수

비밀 값은 저장소에 두지 않고 환경 변수로 받는다
([01-overview.md](../docs/architecture/01-overview.md)). 암호화해서 저장소에 넣지 않는다.

| 이름 | 필요한 곳 | 설명 |
|---|---|---|
| `DB_URL` | 운영 | 예: `jdbc:mysql://<호스트>:3306/<데이터베이스>` |
| `DB_USERNAME` | 운영 | 이 서비스 전용 계정 |
| `DB_PASSWORD` | 운영 | **비밀** |
| `AUTH_TOKEN_SECRET` | 운영 | **비밀.** 접근 토큰 서명 열쇠. 32바이트 이상 |
| `KAKAO_APP_ID` | 운영 | 카카오 앱 번호. 비밀이 아니다. 로컬은 `application-local.yml`에 적혀 있다 |

로컬과 테스트는 아무것도 넣지 않아도 된다. 프로필별 설정 파일에 값이 들어 있고, 그 값들은 로컬에서만
쓰는 가짜 값이다.

### 서명 열쇠 만들기

```bash
openssl rand -base64 48
```

저장소에 적힌 개발용 서명 열쇠로는 `local`과 `test` 프로필에서만 띄울 수 있다. 다른 프로필에서 그 값을
쓰면 **서버가 시작을 거부한다.** 저장소가 공개되어 있어 누구나 볼 수 있는 값이기 때문이다.

### 빠뜨렸을 때

`AUTH_TOKEN_SECRET`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`가 없으면 서버가 뜨지 않는다. 조용히
기본값으로 넘어가지 않으므로, 떴다면 값이 들어간 것이다.

`KAKAO_APP_ID`가 없으면 서버는 뜨지만 카카오 로그인이 `INVALID_SOCIAL_TOKEN`으로 막히고 시작할 때
경고가 남는다.

## 테스트

```bash
./gradlew test
```

Testcontainers가 MySQL 8.4 컨테이너를 띄운다. 처음 한 번은 이미지를 내려받느라 시간이 걸린다.

H2는 쓰지 않는다. 정원 초과 방지가 행 잠금에 기대고 있어, 잠금 동작이 다른 H2로는 결과를 믿을 수 없다.

## 확인 스크립트

자동 테스트로는 확인할 수 없는 것(실제 카카오 토큰이 필요한 흐름)을 직접 확인한다.
서버를 `KAKAO_APP_ID`와 함께 띄워 두고 실행한다. 토큰은
[카카오 REST API 테스트 도구](https://developers.kakao.com/docs/latest/ko/tool/rest-api-test)에서 받는다.

```bash
./scripts/kakao-signup-check.sh <카카오 액세스 토큰>   # 가입, 로그인, 토큰 재발급, 로그아웃 (S01)
./scripts/meetup-check.sh <카카오 액세스 토큰>         # 모집 글 올리기, 찾기, 상세 (S03~S06)
```

서버 주소를 두 번째 인자로 넘길 수 있다. 토큰은 저장소에도 문서에도 남기지 않는다.

## 폴더

```
src/main/java/com/minton/match/
├─ MatchApiApplication.java
├─ common/        공통 응답, 예외 처리, 설정
├─ auth/          로그인, 토큰
├─ member/        회원, 프로필, 선호 동네
├─ meetup/        모집 글, 급수 구간, 신청, 참가
├─ chat/          채팅
├─ notification/  푸시, 빈자리 알림
├─ trust/         노쇼, 후기
└─ moderation/    신고, 차단
```

기능 패키지는 코드가 들어갈 때 만든다. 패키지 안은 `web`, `service`, `domain`, `repository`로 나눈다.

## 오류 응답

모든 오류는 같은 형식으로 나간다. 앱과 웹은 `code`로 분기하고 `message`를 보여준다.

```json
{
  "code": "INVALID_REQUEST",
  "message": "입력한 내용을 다시 확인해 주세요",
  "fields": [{ "field": "areaCodes", "message": "동네는 3곳까지 고를 수 있어요" }]
}
```

`fields`는 입력 값이 잘못됐을 때만 들어간다. 기능별 코드는 해당 패키지에서 `ErrorCode`를 구현해 추가한다.
문구는 디자인 시스템의 기준(`~해요`체, 마침표 없음)을 따른다. 화면에 그대로 보여줄 수 있어야 한다.

딱 한 곳, 모집 글을 올리다 나는 `409 MEETUP_DUPLICATED`만 `meetupId`를 더해 내보낸다. 앱이 먼저 올라간
글의 상세로 보낼 수 있어야 하기 때문이다(D35). 모든 오류가 쓰는 형식에 칸을 더하지는 않는다.

## 문서

- 할 일: [docs/tasks/](docs/tasks/)
- 다른 세션에 보내는 요청: [docs/requests.md](docs/requests.md)
- API 명세: [shared/api-spec/](../shared/api-spec/README.md)

> 이 컴퓨터의 다른 프로젝트가 3307(MariaDB)과 5432~5436을 쓰고 있어 3306을 쓴다.
