# api (match-api)

minton-match 백엔드. 앱과 웹이 함께 쓰는 API다.

| 항목 | 값 |
|---|---|
| Java | 25 (Gradle 툴체인이 맞춘다) |
| Spring Boot | 4.2.1 |
| 데이터베이스 | PostgreSQL 18 |
| 빌드 | Gradle 래퍼 (`./gradlew`) |

스키마는 JPA `ddl-auto`로 만든다. 마이그레이션 도구는 쓰지 않는다.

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

이 값은 로컬 전용이라 비밀 값이 아니다. 운영 접속 정보는 환경 변수(`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`)로 받는다.

컨테이너를 내리려면:

```bash
docker compose down
```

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
