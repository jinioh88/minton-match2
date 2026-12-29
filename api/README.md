# api (match-api)

minton-match 백엔드. 앱과 웹이 함께 쓰는 API다.

| 항목 | 값 |
|---|---|
| Java | 25 (Gradle 툴체인이 맞춘다) |
| Spring Boot | 4.2.1 |
| 데이터베이스 | PostgreSQL 18 |
| 빌드 | Gradle 래퍼 (`./gradlew`) |

스키마는 JPA `ddl-auto`로 만든다. 마이그레이션 도구는 쓰지 않는다. 아래 [스키마 바꾸기](#스키마-바꾸기)를 함께 본다.

## 준비

Docker Desktop이 켜져 있어야 한다. 로컬 실행과 테스트 모두 컨테이너로 PostgreSQL을 띄운다.

## 로컬 실행

```bash
./gradlew bootRun --args='--spring.profiles.active=local'
```

`compose.yaml`의 PostgreSQL이 함께 뜨고, 접속 정보는 Spring Boot가 Compose에서 읽어 넣는다. 따로 환경 변수를 넣지 않아도 된다.

확인:

```bash
curl http://localhost:8080/actuator/health   # {"status":"UP"}
open http://localhost:8080/swagger-ui.html
```

데이터베이스에 직접 붙을 때:

```
host=localhost port=5436 database=minton user=minton password=local-only
```

이 값은 로컬 전용이라 비밀 값이 아니다. 운영 값은 아래 환경 변수로 받는다.

컨테이너를 내리려면:

```bash
docker compose down
```

## 스키마 바꾸기

`ddl-auto=update`는 **테이블과 컬럼을 더하기만 한다.** 이미 있는 것을 바꾸거나 지우지 않는다.
특히 걸리는 것이 열거형 컬럼의 CHECK 제약이다.

Hibernate는 `@Enumerated(STRING)` 컬럼에 허용 값을 나열한 CHECK 제약을 만든다.

```sql
CHECK (skill_level IN ('BEGINNER','D','C','B','A'))
```

여기에 enum 값을 더해도 `update`는 제약을 고치지 않는다. 그래서 **코드에는 새 값이 있는데 저장하면 실패한다.**
테스트는 테이블을 새로 만들어(`create-drop`) 이 문제가 드러나지 않으므로, 테스트가 통과한다고 안심하면 안 된다.

2026-12-29에 급수 `S`를 더하면서 실제로 겪었다. 로컬에서 확인한 내용이다.

```
ERROR: new row for relation "member" violates check constraint "member_skill_level_check"
```

### 바꾸는 방법

로컬은 컨테이너를 내렸다 올리면 된다. `compose.yaml`에 볼륨이 없어 데이터가 남지 않는다.

```bash
docker compose down && docker compose up -d
```

**운영은 백업한 뒤 직접 SQL을 실행한다**([ADR 0004](../docs/architecture/adr/0004-database.md)).
급수 `S`를 더할 때 쓴 SQL이다. 로컬에서 확인했다.

```sql
ALTER TABLE member DROP CONSTRAINT member_skill_level_check;
ALTER TABLE member ADD CONSTRAINT member_skill_level_check
    CHECK (skill_level IN ('BEGINNER','D','C','B','A','S'));
```

### 미리 확인하는 법

배포 전에 제약을 들여다본다.

```bash
docker compose exec -T postgres psql -U minton -d minton \
  -c "select conname, pg_get_constraintdef(oid) from pg_constraint
      where conrelid='member'::regclass and contype='c';"
```

## 환경 변수

비밀 값은 저장소에 두지 않고 환경 변수로 받는다
([01-overview.md](../docs/architecture/01-overview.md)). 암호화해서 저장소에 넣지 않는다.

| 이름 | 필요한 곳 | 설명 |
|---|---|---|
| `DB_URL` | 운영 | 예: `jdbc:postgresql://<호스트>:5432/<데이터베이스>` |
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

Testcontainers가 PostgreSQL 18 컨테이너를 띄운다. 처음 한 번은 이미지를 내려받느라 시간이 걸린다.

H2는 쓰지 않는다. 정원 초과 방지가 행 잠금에 기대고 있어, 잠금 동작이 다른 H2로는 결과를 믿을 수 없다.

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
  "message": "요청 값이 올바르지 않습니다.",
  "fields": [{ "field": "nickname", "message": "비어 있을 수 없습니다" }]
}
```

`fields`는 입력 값이 잘못됐을 때만 들어간다. 기능별 코드는 해당 패키지에서 `ErrorCode`를 구현해 추가한다.

## 문서

- 할 일: [docs/tasks/](docs/tasks/)
- 다른 세션에 보내는 요청: [docs/requests.md](docs/requests.md)
- API 명세: [shared/api-spec/](../shared/api-spec/README.md)

> 포트 5436을 쓰는 이유: 이 컴퓨터에서 다른 프로젝트가 5432~5435를 이미 쓰고 있다.
