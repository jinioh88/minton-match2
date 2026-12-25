# API 변경 기록

최근 변경을 위에 적는다.

| 날짜 | 바뀐 API | 내용 | 호환 여부 | 영향 | 요청 |
|---|---|---|---|---|---|
| 2026-12-23 | (최초) `auth/social-login`, `auth/signup`, `auth/token`, `auth/logout`, `members/me`, `members/me/profile`, `members/nickname-availability`, `skill-levels`, `areas` | S01 일부(카카오)와 S02의 명세 초안. 리뷰 전이다 | 해당 없음 | app, web | - |
| 2026-12-25 | 위와 같음 | 구현을 마치고 명세를 실제 동작에 맞춤: 로그아웃은 모든 기기에서 로그아웃됨, 닉네임 규칙 확정(2~12자, 한글·영문·숫자), 선호 동네는 코드 순서, `PROVIDER_NOT_SUPPORTED`와 `PROFILE_REQUIRED` 추가 | 해당 없음(첫 공개 전) | app, web | - |
