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
| 2026-12-29 | `POST /api/v1/auth/token` | 잠긴 행을 **기다리지 않고 바로 실패**하도록 바꿨다(`FOR UPDATE NOWAIT`). MySQL의 기본 잠금 대기가 50초라, 기다리면 다시 하는 횟수만큼 곱해져 요청이 2분 넘게 매달릴 수 있었다. 이제 늦어도 1초 안에 `200`, `401`, `503` 중 하나가 나간다 | 고침 | app, web | 공통 세션 |
| 2026-12-29 | (초안) `POST /api/v1/meetups`, `GET /api/v1/meetups`, `GET /api/v1/meetups/calendar`, `GET /api/v1/meetups/{meetupId}` | S03~S06의 명세 **초안**. 구현 전이라 [openapi-draft.yaml](openapi-draft.yaml)에 따로 뒀다. 리뷰가 끝나고 구현하면서 `openapi.yaml`로 옮긴다. **앱과 웹은 아직 쓸 수 없다** | 해당 없음(초안) | app, web | 공통 세션 |
| 2026-12-30 | `POST /api/v1/meetups`, `GET /api/v1/meetups`, `GET /api/v1/meetups/calendar`, `GET /api/v1/meetups/{meetupId}` | **S03~S06을 구현하고 초안을 `openapi.yaml`로 옮겼다.** 이제 호출할 수 있다. 결정 필요 D18~D35는 사용자 승인대로다 | 더해짐 | app, web | 공통 세션 |
| 2026-12-30 | `MeetupSlotView.forMe` | 구간의 `forMe`도 **네 가지 기준을 모두** 본다(급수, 자리, 성별, 내가 올린 글이 아닐 것). 초안은 1~3번만 본다고 적어 카드의 `forMe`와 어긋났다. 내가 올린 글에서는 모든 구간이 `false`다. 급수만 보는 값은 `myLevelInRange`로 따로 준다 | 고침(초안 단계) | app | [app R6](../../app/docs/requests.md) |
| 2026-12-30 | `MeetupSlotView.label`, `slots`, `composition` | 급수 구간과 급수 구성을 **높은 급수부터** 돌려준다. 구간 이름도 `B~C`, `D~초심`처럼 높은 급수를 앞에 쓴다. 시안의 카드와 차례를 맞췄다. 초안은 낮은 급수부터라고 적었다 | 고침(초안 단계) | app, web | 공통 세션 |
| 2026-12-30 | `POST /api/v1/meetups` 400 | 시각이 30분 단위가 아니면 `MEETUP_TIME_UNIT_INVALID`. 초안의 400 목록에 빠져 있었다 | 더해짐(초안 단계) | app, web | - |
| 2026-12-30 | 토큰이 필요한 모든 API | **토큰이 올바르지 않을 때도 오류 형식(`{code, message}`)으로 답한다.** 전에는 본문 없이 401만 나갔다. 조회 세 곳이 선택 인증이 되면서 앱이 "비회원인지 토큰이 만료됐는지"를 가려야 해 함께 고쳤다 | 고침 | app, web | - |
| 2026-12-30 | `POST /api/v1/meetups` | **장소 이름 끝에 공백이 있으면 같은 글이 두 번 올라가던 것을 고쳤다**(D35가 뚫려 있었다). 같은 글인지 보는 값과 저장하는 값이 달랐다. 이제 장소 이름과 설명의 앞뒤 공백을 받는 즉시 털고, 다듬은 뒤의 길이로 2~30자를 잰다. 공백만 보내면 `400`, 설명이 공백뿐이면 적지 않은 것으로 본다 | 고침 | app, web | 공통 세션 |
| 2026-12-30 | `GET /api/v1/meetups` | **자리표(`cursor`)는 받을 때와 같은 조건에서만 쓸 수 있다.** 로그인 상태나 `onlyForMe`가 바뀐 뒤 쓰면 `400 INVALID_CURSOR`다. 전에는 로그인 뒤에 쓰면 `500`, 반대 방향은 `200`이지만 글을 건너뛸 수 있었다. 받으면 `cursor` 없이 처음부터 다시 부른다 | **바뀜** | app, web | 공통 세션 |
| 2026-12-30 | 값을 받는 모든 API | **형식이 맞지 않는 값에 `500`이 아니라 `400 INVALID_REQUEST`가 나간다.** 예: `dateFrom=2026-13-01`, `skillLevels=Z`, `/meetups/abc`, `slots`·`reservedMembers`·`matchTypes` 목록 안의 `null` | 고침 | app, web | 공통 세션 |
| 2026-12-30 | `GET /api/v1/meetups` | 손으로 만든 자리표에 아주 큰 시각이 들어오면 `500`이던 것을 고쳤다. 데이터베이스의 `DATETIME` 범위를 넘는 값이 조회까지 내려갔다. 이제 `400 INVALID_CURSOR`다 | 고침 | app, web | 공통 세션 |
| 2026-12-30 | `POST /api/v1/meetups` 409 | `MEETUP_LIMIT_EXCEEDED`의 안내 문구를 `모집 중인 글이 너무 많아요` → **`모집 중인 글은 10개까지 올릴 수 있어요`**로 바꿨다. 앱이 서버 문구를 그대로 보여주는데 몇 개까지인지 알 수 없었다. 코드와 상태(409), 10개 제한은 그대로다 | 문구만 바뀜 | app, web | 공통 세션 |
| 2026-12-30 | (초안) `/meetups/{id}/applications`, `/applications/{id}/approve`·`/reject`, `/meetups/{id}/participants`, `/meetups/{id}/close`·`/cancel`, `/members/me/meetups` | S07, S08, S10, S11 일부, S12의 명세 **초안**. 구현 전이라 [openapi-draft.yaml](openapi-draft.yaml)에 따로 뒀다. **상세의 `takenCount`가 실제 승인 인원이 되고** `myApplication`, `myParticipation`, `pendingApplicationCount`가 더해진다 | 해당 없음(초안) | app, web | 공통 세션 |
| 2026-12-30 | (초안 보완) 위 범위 전체 | 리뷰에서 열세 가지를 보완했다. **시작 시각부터는 참가 취소도 글 취소도 승인도 할 수 없다**(`MEETUP_ALREADY_STARTED`), 마감도 되돌릴 수 없다, 신청 뒤 급수를 바꿔도 신청과 구간은 그대로이고 신청자 정보에 두 급수를 모두 보여준다, 신청자 정보에 구력·레슨 기간·소개를 더한다, 내 모임의 예정/지난은 **종료 시각** 기준(진행 중은 예정), 급수 구성에 승인된 참가자의 급수를 더한다, 상세에 `scheduleConflict`를 더한다, 상세에 더해지는 값의 형식과 `null` 규칙을 `MeetupDetailAdditions`에 적었다 | 해당 없음(초안) | app, web | 공통 세션, app |
| 2027-01-01 | `/meetups/{id}/applications`, `/applications/{id}/approve`·`/reject`, `/meetups/{id}/participants`, `/meetups/{id}/participants/me`, `/meetups/{id}/close`·`/cancel`, `/members/me/meetups` | **S07, S08, S10, S11 일부, S12를 구현하고 초안을 `openapi.yaml`로 옮겼다.** 이제 호출할 수 있다 | 더해짐 | app, web | 공통 세션 |
| 2027-01-01 | `GET /api/v1/meetups`, `GET /api/v1/meetups/{id}` | **`takenCount`가 이제 실제 승인 인원이다**(전에는 늘 `0`). 남은 자리, `초보 환영` 배지, `내 급수만` 필터가 모두 이 값을 따른다. **급수 구성에 승인된 참가자의 급수가 들어간다**(신청 당시 급수). 상세에 `myApplication`, `myParticipation`, `pendingApplicationCount`, `scheduleConflict`가 더해지고 `myEligibility`에 이유 셋(`ALREADY_APPLIED`, `ALREADY_PARTICIPATING`, `APPLICATION_REJECTED`)이 늘었다 | **바뀜** | app, web | 공통 세션 |
| 2027-01-01 | `GET /meetups/{id}/applications`, `/participants`, 상세의 `myApplication`·`myParticipation` | **끼워 넣은 구간(`slot`)의 `takenCount`와 `seatsLeft`에 실제 인원이 들어간다.** 그동안 `0`과 정원을 넣어 자리가 찼는데도 화면의 승인 버튼이 열릴 수 있었다. 그 자리에서는 내 급수 표시(`forMe`, `myLevelInRange`)를 넣지 않는다 | 고침 | app, web | [web R8](../../web/docs/requests.md) |
| 2027-01-01 | `409 SLOT_FULL` | 문구를 `내 급수 구간의 자리가 찼어요` → **`이 구간의 자리가 모두 찼어요`**로 바꿨다. 같은 코드가 신청할 때와 승인할 때 모두 나는데, 승인하는 주최자에게는 자기 급수로 읽혔다. 코드와 상태는 그대로 | 문구만 바뀜 | app, web | [app R8](../../app/docs/requests.md) |
| 2027-01-01 | `POST /applications/{id}/approve`·`/reject` | **동시에 승인하면 구간 정원을 넘던 것을 고쳤다.** 글을 잠그기 전에 신청을 읽어, `REPEATABLE READ`에서 잠그기 전 시점의 인원을 세고 있었다. 이제 잠그는 조회가 트랜잭션의 첫 조회다. 응답 형식은 그대로 | 고침 | app, web | 공통 세션 |

