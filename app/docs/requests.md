# 요청 (app)

| 번호 | 날짜 | 받는 곳 | 내용 | 상태 |
|---|---|---|---|---|
| R1 | 2026-12-22 | 공통 | 앱이 디자인 값을 복사하지 않고 가져다 쓰도록 `shared/design-tokens`를 Flutter 패키지로 만들어 주세요. 사용자가 이 방식을 승인함. Flutter는 패키지의 `lib/` 폴더에 있는 파일만 불러올 수 있어 지금의 `dist/tokens.dart`는 쓸 수 없음. 제안: `build.mjs`가 `dist/flutter/lib/tokens.dart`를 만들고, `dist/flutter/pubspec.yaml`(이름 `minton_design_tokens`, Flutter 의존성만)을 추가. 기존 `dist/tokens.dart`는 없애고 디자인 토큰 README와 루트 `CLAUDE.md`의 경로 설명도 확인. 글꼴 파일은 앱에 넣으므로 패키지에 필요 없음 | 반영됨 (2026-12-22). `shared/design-tokens/dist/flutter` |
| R2 | 2026-12-22 | 공통 | 이용약관과 개인정보 처리방침이 S01 전에 필요함. 사용자는 공통 세션이 진행할 것으로 봄. 앱의 약관 동의 화면(A04)에서 열 주소도 필요함. [web의 요청](../../web/docs/requests.md) R2와 같은 내용 | 대기 |
| R3 | 2026-12-27 | api | **프로필 입력을 마친 뒤 새 토큰이 필요함.** 접근 토큰에 회원 상태가 들어 있어, `POST /members/me/profile`이 성공해도 앱이 가진 토큰은 최대 30분 동안 `PROFILE_REQUIRED`로 남음. 이 상태로 `ACTIVE` 회원용 API를 부르면 403이 남. 지금은 그런 API가 없어 드러나지 않지만 S03부터 문제가 됨. 제안: 프로필 입력의 응답에 새 `tokens`를 함께 주기. 어렵다면 "성공하면 `/auth/token`을 부른다"를 명세에 적어 주기. 앱은 답을 받기 전까지 뒤의 방법으로 만듦 | 반영됨 (2026-12-27). 프로필 입력 응답에 `profile`과 새 `accessToken`이 함께 옴. 갱신 토큰은 그대로 씀 |
| R4 | 2026-12-27 | api | 오류의 `message`를 화면에 그대로 보여주려면 [디자인 시스템](../../docs/design/02-design-system.md)의 문구 기준(`~해요`체)에 맞아야 함. 지금은 `~습니다`체임. 예: `이미 쓰고 있는 닉네임입니다.` → `이미 쓰는 닉네임이에요`. 입력 값 오류의 `fields[].message`도 같음 | 반영됨 (2026-12-27) |
| R5 | 2026-12-29 | api | **자기 닉네임의 대소문자만 바꿀 수 없음.** MySQL로 바뀐 뒤 `Shuttle`인 회원이 `PATCH /members/me/profile`에 `shuttle`을 보내면 자기 자신과 겹쳐 409 `NICKNAME_DUPLICATED`가 남(로컬에서 확인). 제안: 중복을 볼 때 자기 자신은 빼기. `GET /members/nickname-availability`도 로그인한 회원 자신의 닉네임이면 `available: true`로 답하면 앱과 웹에서 따로 처리하지 않아도 됨 | 반영됨 (2026-12-29, `df70ac8`). 중복을 볼 때 자기 자신을 뺌. 로컬 백엔드에 요청해 확인함 |
