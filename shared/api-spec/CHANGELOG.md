# API 변경 기록

최근 변경을 위에 적는다.

| 날짜 | 바뀐 API | 내용 | 호환 여부 | 영향 | 요청 |
|---|---|---|---|---|---|
| 2026-12-23 | (최초) `auth/social-login`, `auth/signup`, `auth/token`, `auth/logout`, `members/me`, `members/me/profile`, `members/nickname-availability`, `skill-levels`, `areas` | S01 일부(카카오)와 S02의 명세 초안. 리뷰 전이다 | 해당 없음 | app, web | - |
| 2026-12-25 | 위와 같음 | 구현을 마치고 명세를 실제 동작에 맞춤: 로그아웃은 모든 기기에서 로그아웃됨, 닉네임 규칙 확정(2~12자, 한글·영문·숫자), 선호 동네는 코드 순서, `PROVIDER_NOT_SUPPORTED`와 `PROFILE_REQUIRED` 추가 | 해당 없음(첫 공개 전) | app, web | - |
| 2026-12-27 | `POST /api/v1/members/me/profile` 응답 | 프로필 입력 응답이 `{profile, accessToken, accessTokenExpiresIn}`으로 바뀜. 가입 전에 받은 접근 토큰은 프로필을 끝낸 뒤에도 `PROFILE_REQUIRED`로 남아 403이 나는 문제를 고침. 갱신 토큰은 그대로 쓴다 | 바뀜(아직 쓰는 곳 없음) | app, web | [app R3](../../app/docs/requests.md) |
| 2026-12-27 | 모든 오류의 `message`, `fields[].message` | 디자인 시스템의 문구 기준에 맞춰 `~해요`체로 바꾸고 마침표를 뺌. 코드(`code`)는 그대로 | 문구만 바뀜 | app, web | [app R4](../../app/docs/requests.md) |
| 2026-12-29 | `SkillLevel`을 쓰는 모든 API, `GET /api/v1/skill-levels` | **급수가 6단계가 됐다**: `초심 < D < C < B < A < S`. 선수 출신용 `S` 추가. 급수별 설명 문구를 [급수 기준](../../docs/product/03-skill-levels.md)대로 채움 | 값이 늘어남(기존 값은 그대로) | app, web | 공통 세션 |
| 2026-12-29 | `POST /api/v1/auth/signup` | **가입에 필요한 약관이 이용약관 하나로 줄었다.** 개인정보 처리방침은 동의받지 않고 링크로 안내만 한다(L3). `TermsType` enum에서 `PRIVACY_POLICY`를 뺐고, 보내면 `INVALID_REQUEST`. `agreedTerms`가 비면 `TERMS_NOT_AGREED` | **바뀜**(아직 쓰는 곳 없음) | app, web | 공통 세션 |
| 2026-12-29 | `TermsAgreement.version` | 약관 판은 문서의 **시행일**을 `YYYY-MM-DD`로 적는 것으로 확정 | 설명만 바뀜 | app, web | 공통 세션 |
| 2026-12-29 | `GET /api/v1/members/nickname-availability`, `PATCH /api/v1/members/me/profile` | **닉네임 중복을 볼 때 자기 자신을 뺀다.** 자기 닉네임의 대소문자만 바꾸는 것이 막혀 있었다. 자기 닉네임은 `available: true`. 닉네임은 데이터베이스를 MySQL로 옮기며 **대소문자를 구분하지 않게 됐다** | 고침 | app, web | [app R5](../../app/docs/requests.md) |
| 2026-12-29 | `PATCH /api/v1/members/me/profile` | **`PROFILE_REQUIRED` 회원은 더 이상 쓸 수 없다**(403). 설명과 달리 열려 있었다. 가입 마무리는 `POST`를 쓴다 | 고침 | app |
| 2026-12-29 | 모든 API | JSON이 아닌 본문은 `415 UNSUPPORTED_MEDIA_TYPE`. 쿼리 파라미터가 빠지거나 값이 틀리면 `400 INVALID_REQUEST`. 전에는 `500`이었다 | 고침 | app, web |
| 2026-12-29 | `POST`·`PATCH /api/v1/members/me/profile`, `GET /api/v1/members/me` | **선택 정보(구력, 레슨 기간, 소개)를 적을 때 동의를 받는다**(L10). 요청에 `optionalInfoConsent`(안내문 시행일)를 더했고, 동의 없이 적으면 `400 OPTIONAL_INFO_CONSENT_REQUIRED`. 지우거나 안 보내면 동의가 필요 없고, 한 번 동의하면 다시 보내지 않아도 된다. `GET /members/me`에 동의 기록이 들어간다 | **바뀜**(선택 정보를 보내던 요청) | app, web | 공통 세션 |
| 2026-12-29 | `POST /api/v1/auth/signup` | 가입 요청의 `agreedTerms`로 `OPTIONAL_PROFILE_INFO`를 보내면 `INVALID_REQUEST`. 선택 정보 동의는 이용약관 동의와 묶지 않는다 | 고침 | app |
| 2026-12-29 | `POST /api/v1/auth/token` | 같은 갱신 토큰을 동시에 보내면 드물게 `500`이 났다(MySQL 교착 상태). 지우기 전에 행을 잠가 한 번에 하나씩 지나가게 고쳤다. 이제 하나만 `200`, 나머지는 `401` | 고침 | app, web |
| 2026-12-29 | `GET /api/v1/members/me` | 명세가 `optionalInfoConsent`를 "응답에 들어가지 않는다"고 적었으나 실제로는 `null`이 온다. 다른 선택 항목과 같다. 명세를 실제 동작에 맞췄다 | 설명만 바뀜 | app, web |
| 2026-12-29 | `POST /api/v1/auth/token` | 잠금 경합이 나면 서버가 트랜잭션을 새로 시작해 **몇 번 다시 해 본다.** 그래도 안 되면 `401`이 아니라 **`503 SERVICE_BUSY`**다. 전에는 잠금을 못 잡으면 바로 401이 나가, 토큰이 멀쩡한데도 앱이 로그아웃시킬 수 있었다 | 고침 | app, web | 공통 세션 |
| 2026-12-29 | `POST /api/v1/auth/token` | 잠긴 행을 **기다리지 않고 바로 실패**하도록 바꿨다(`FOR UPDATE NOWAIT`). MySQL의 기본 잠금 대기가 50초라, 기다리면 다시 하는 횟수만큼 곱해져 요청이 2분 넘게 매달릴 수 있었다. 이제 늦어도 0.5초 안에 `200`, `401`, `503` 중 하나가 나간다 | 고침 | app, web | 공통 세션 |
