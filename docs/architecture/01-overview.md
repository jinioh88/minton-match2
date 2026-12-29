# 아키텍처 (초안)

- 상태: 초안. 기존 AWS 사양을 확인한 뒤 확정
- 작성일: 2026-12-22
- 기준: [요구사항](../product/02-requirements.md), [베타 백로그](../../shared/backlog/01-beta.md)

## 전제

- **[확정]** 백엔드 Spring, 앱 Flutter, 웹 Next.js
- **[확정]** 새로 늘어나는 서버 비용은 월 1만 원 이하. 이미 사용 중인 EC2나 Lightsail, RDS, S3나 도메인을 활용한다.
- 혼자 운영하므로 관리할 구성 요소를 최소로 한다.

## 전체 구조

```mermaid
flowchart LR
  APP[Flutter 앱] -->|HTTPS, WebSocket| API
  WEB[Next.js 웹<br/>이용자 화면, 공유 페이지, 관리자] -->|HTTPS| API
  subgraph AWS 기존 서버
    API[Spring Boot API]
  end
  API --> DB[(기존 RDS<br/>전용 데이터베이스)]
  API -->|푸시| FCM[Firebase FCM]
  API -->|토큰 확인| OAUTH[로그인 제공사 5곳]
  FCM --> APP
```

## 기술 스택

버전은 2026-12-22에 공식 문서에서 확인했다.

| 영역 | 선택 | 이유 |
|---|---|---|
| 백엔드 | Java 25, Spring Boot 4.2, JPA (`ddl-auto`로 테이블 관리) | 익숙한 Spring. Java 25는 이 컴퓨터에 설치되어 있고 [Boot 4.2 지원 범위](https://docs.spring.io/spring-boot/system-requirements.html)(17~27)에 들어감 |
| 앱 | [Flutter 3.50](https://docs.flutter.dev/release/release-notes) | 하나의 코드로 iOS와 Android |
| 웹 | [Next.js 16](https://nextjs.org/blog), TypeScript | 모집 글마다 다른 링크 미리보기를 서버에서 만들 수 있음 |
| 데이터베이스 | 기존 RDS의 MySQL 8.4에 전용 데이터베이스와 계정 추가 ([0004](adr/0004-database.md)) | 새 비용 없음 |
| 푸시 | Firebase Cloud Messaging | [무료](https://firebase.google.com/pricing) |
| API 명세 | OpenAPI | 웹과 앱의 타입, 클라이언트 생성 |
| 배포 | Docker, GitHub Actions | 서버에서 직접 빌드하지 않아 메모리 부담이 적음 |

## 주요 설계

### 백엔드는 하나의 애플리케이션으로 만든다

기능별 패키지로 나누되 서버는 하나만 둔다: `auth`, `member`, `meetup`(모집 글, 신청, 참가), `chat`, `notification`, `trust`(노쇼, 후기), `moderation`(신고, 차단). 자세한 이유는 [0002](adr/0002-single-server.md)에 있다.

### 정원 초과를 막는다

승인과 초대 참가는 해당 급수 구간의 행을 잠근 뒤 인원을 세고 추가한다. 두 사람을 동시에 승인해도 정원을 넘지 않는다. 이 동작은 자동 테스트로 확인한다.

### 채팅

- 보내기는 일반 API로 저장하고, 받기는 WebSocket으로 전달한다.
- 연결이 끊기면 마지막으로 받은 메시지 이후를 다시 조회한다.
- 앱이 닫혀 있으면 푸시로 알린다.
- 서버가 하나이므로 별도의 메시지 중계 서버는 두지 않는다.

### 알림

- 신청 승인 같은 변경과 보낼 알림을 한 번에 저장하고, 백그라운드 작업이 발송한다. 발송에 실패해도 다시 시도할 수 있다.
- 빈자리 알림은 회원과 모집 글의 조합마다 기록해 같은 자리를 반복해서 알리지 않는다.
- 모임 전 안내, 자동 마감, 종료된 모임의 채팅 삭제, 보관 기간이 지난 신고와 접속 기록 삭제는 정해진 간격으로 실행한다.

### 로그인

앱이나 웹에서 받은 제공사 토큰을 서버가 확인하고, 서비스 자체 토큰을 발급한다. 웹은 토큰을 스크립트가 읽을 수 없는 쿠키에 둔다. 자세한 내용은 [0003](adr/0003-social-login.md)에 있다.

### 시간

시각은 UTC로 저장하고 화면에는 한국 시간으로 표시한다.

## 비용

| 항목 | 새로 드는 비용 | 조건 |
|---|---|---|
| API 서버 | 0원 | 기존 서버의 여유 메모리가 1GB 이상일 때 |
| 데이터베이스 | 0원 | 기존 RDS에 연결과 저장 공간 여유가 있을 때 |
| 웹 | 0원 | [Vercel Hobby](https://vercel.com/docs/plans/hobby) 사용량 안. 초과하면 멈출 수 있음 |
| 푸시 | 0원 | |
| 도메인 | 0원 | 기존 도메인의 하위 주소 사용. 새로 사면 추가 |

여유 메모리 1GB는 Spring Boot에 필요한 양을 넉넉히 잡은 추정치이며, 첫 배포 때 측정한다.

**기존 서버를 쓸 수 없으면 예산이 빠듯하다.** [Lightsail](https://aws.amazon.com/lightsail/pricing/)은 메모리 1GB가 월 7달러, 2GB가 월 12달러다(공인 IPv4 포함). 환율을 1,400원으로 가정하면 약 9,800원과 16,800원이고, 세금은 별도다.

앱 스토어 개발자 계정 비용은 예산과 별도로 본다.

## 운영

- **환경:** 개발은 각자 컴퓨터의 Docker, 운영은 기존 AWS. 테스트용 서버는 비용 때문에 두지 않는다.
- **비밀 값:** 저장소에 올리지 않고 GitHub Actions와 서버의 환경 변수로 관리한다.
- **백업:** RDS 자동 백업을 켜고, 출시 전에 복구를 한 번 연습한다.
- **감시:** 상태 확인 주소를 외부에서 점검하고, 오류 로그에 개인정보를 남기지 않는다.
- **기존 서비스 보호:** 컨테이너 메모리에 상한을 두고 DB 연결 수를 제한해 같은 서버의 다른 서비스에 영향을 주지 않는다.

## 확인할 것

- [ ] 기존 서버: 종류, 메모리와 여유량, 운영체제, 지역, 이미 실행 중인 서비스
- [x] 기존 RDS: MySQL Community 8.4.8, `db.t4g.micro`, 서울 리전 (2026-12-29)
- [ ] 기존 RDS의 여유 메모리, 저장 공간, 연결 수와 백업 보관 일수
- [ ] 사용할 도메인
- [x] Vercel Hobby 약관: [개인적이거나 비상업적인 용도](https://vercel.com/legal/terms)만 된다 (2026-12-29). 광고나 결제를 넣기 전에 다시 확인한다
