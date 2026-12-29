# 카카오 개발자 앱 등록

- 작성일: 2026-12-29 (2026-12-29 등록 완료 반영)
- 필요한 이유: S01(카카오 가입과 로그인)을 실제로 눌러 확인하려면 앱 등록이 있어야 한다
- 확인한 문서: [카카오 로그인 설정하기](https://developers.kakao.com/docs/latest/ko/kakaologin/prerequisite),
  [앱 설정](https://developers.kakao.com/docs/latest/ko/app-setting/app),
  [REST API 레퍼런스](https://developers.kakao.com/docs/latest/ko/kakaologin/rest-api) (2026-12-29 확인)

## 서버가 필요한 것은 하나뿐이다

서버는 앱이 보낸 토큰을 카카오에 물어보기만 한다.

```
GET https://kapi.kakao.com/v1/user/access_token_info
Authorization: Bearer <앱이 받은 액세스 토큰>

→ { "id": 123456789, "expires_in": 7199, "app_id": 1234 }
```

`id`를 회원 번호로 쓰고, `app_id`가 **우리 앱 번호와 같은지** 확인해 남의 앱 토큰을 막는다.

이 호출에는 REST API 키도 클라이언트 시크릿도 필요 없다. 그래서 서버에 넣을 값은 **앱 ID(숫자) 하나**다.

```
KAKAO_APP_ID=1234
```

비밀 값이 아니지만, 환경마다 다를 수 있어 환경 변수로 받는다.

## 사용자가 할 일

[카카오디벨로퍼스](https://developers.kakao.com)에 카카오 계정으로 로그인한 뒤 진행한다.

| 순서 | 할 일 | 비고 |
|---|---|---|
| 1 | 앱 만들기 | 앱 이름과 회사명은 **동의 화면에 그대로 노출**되므로 실제 서비스 이름으로 적는다 |
| 2 | [카카오 로그인] > [사용 설정]을 **ON** | OFF면 로그인 요청에서 `KOE004` 오류가 난다 |
| 3 | 리다이렉트 URI 등록 | **앱(네이티브 SDK)만 쓸 때는 등록하지 않아도 된다.** 아래 설명 참고 |
| 4 | 플랫폼 등록 (Android 패키지명·키 해시, iOS 번들 ID) | **앱 세션이 쓰는 값이다.** 값은 app 세션에 물어본다 |
| 5 | 동의항목 확인 | 서버는 회원 번호만 쓰므로 추가로 받을 항목이 없다. SDK가 요구하는 것이 있으면 app 세션이 알려준다 |
| 6 | 앱 ID(숫자) 확인해서 알려주기 | 앱 관리 페이지나 도구 페이지 **상단의 앱 정보 영역**에 있다 |

### 리다이렉트 URI

[설정하기 문서](https://developers.kakao.com/docs/latest/ko/kakaologin/prerequisite)는 리다이렉트 URI를 필수로 적고 있지만,
그 문서는 인가 코드를 주고받는 REST API·웹 흐름을 기준으로 쓰여 있다.
콘솔에서도 이 항목은 REST API 키(웹) 쪽에만 있고, 네이티브 앱 키 설정에는 없다.

앱은 카카오 SDK가 토큰까지 받아 오므로 지금은 등록하지 않는다 (2026-12-29 확인).
웹에서 카카오 로그인을 붙일 때 다시 본다.

실제 토큰으로 확인했을 때 `KOE006`이 나오면 그때 등록한다.

### 하지 않아도 되는 것

- **비즈 앱 전환**: 이메일을 필수 동의로 받을 때 필요하다. 우리는 이메일을 받지 않는다([ADR 0003](../../docs/architecture/adr/0003-social-login.md)).
- **사업자 등록**: 위와 같은 이유로 지금은 필요 없다.

### 주의할 것

- **앱은 서비스당 하나다.** 나중에 새 앱으로 바꾸면 기존 이용자가 모두 다시 가입해야 한다. 처음부터 운영에 쓸 앱으로 만든다.
- 180일 동안 설정 변경이나 API 호출이 없으면 장기 미이용 앱이 된다. 앱 관리 페이지에서 풀 수 있다.

## 등록된 값 (2026-12-29)

| 항목 | 값 | 쓰는 곳 |
|---|---|---|
| 앱 ID | `1716564` | 서버(`KAKAO_APP_ID`). 비밀 값이 아니다 |
| 카카오 로그인 사용 설정 | ON | |
| Android 패키지명 | `com.mintontrip.app` | 앱 |
| Android 키 해시(디버그) | 등록됨. **릴리스용은 미정** | 앱. 출시 전에 추가해야 한다 |
| iOS 번들 ID | `com.mintontrip.app` | 앱 |
| 동의항목 | 추가한 것 없음 | 서버는 회원 번호만 쓰고, Flutter SDK도 추가 동의가 필요 없다 |

앱 ID는 `application-local.yml`에 적어 두었으므로 로컬에서는 환경 변수를 따로 넣지 않아도 된다.
운영에서는 `KAKAO_APP_ID` 환경 변수로 받는다.

## 확인하는 방법

```bash
cd api
./gradlew bootRun --args='--spring.profiles.active=local'
```

앱 ID를 넣지 않으면 뜰 때 이런 경고가 남고, 카카오 로그인은 `INVALID_SOCIAL_TOKEN`으로 막힌다.

```
카카오 앱 번호(social.kakao.app-id)가 설정되지 않아 카카오 로그인이 동작하지 않는다
```

### 앱 없이 서버만 확인하기

Flutter 앱이 없어도 확인할 수 있다. 카카오디벨로퍼스의
[REST API 테스트 도구](https://developers.kakao.com/docs/latest/ko/tool/rest-api-test)에서
본인 카카오 계정의 액세스 토큰을 발급받은 뒤, 아래 스크립트에 넘긴다.

```bash
./scripts/kakao-signup-check.sh <발급받은 액세스 토큰>
```

가입 → 프로필 입력 → 다시 로그인 → 토큰 재발급 → 로그아웃까지 차례로 부르고 단계마다 결과를 적는다.
모두 통과하면 S01의 완료 조건 중 카카오 몫이 확인된 것이다.

직접 불러 보려면:

```bash
curl -X POST http://localhost:8080/api/v1/auth/social-login \
  -H 'Content-Type: application/json' \
  -d '{"provider":"KAKAO","providerAccessToken":"<발급받은 액세스 토큰>"}'
```

- 처음이면 `{"result":"SIGNUP_REQUIRED","signupToken":"..."}`
- 이어서 `POST /api/v1/auth/signup`에 그 `signupToken`과 약관 동의를 보내면 가입이 된다
- 같은 계정으로 다시 로그인하면 `{"result":"LOGIN", ...}`에 같은 `memberId`가 나와야 한다

## 확인 결과 (2026-12-29)

사용자가 실제 카카오 계정 토큰으로 `scripts/kakao-signup-check.sh`를 실행해 15단계 모두 통과했다.
가입, 프로필 입력, 재로그인 시 같은 회원, 토큰 재발급과 차단, 로그아웃을 확인했다.

## 남는 일

앱 등록이 끝나도 아래는 따로 봐야 한다.

- 앱(Flutter)에서 카카오 SDK로 로그인해 토큰을 받는 부분 — app 세션 몫
- 릴리스용 Android 키 해시 등록 — 배포 서명 키를 만든 뒤, 출시 전
- 탈퇴할 때 연결 끊기 호출 — S21에서 한다
- **웹훅(계정 상태 변경, 연결 해제) 설정** — 이용자가 카카오 쪽에서 연결을 끊었을 때 우리 서버가 알 수 있다.
  공개된 서버 주소가 필요하므로 S21(탈퇴)에서 함께 검토한다
- 나머지 로그인 네 가지(네이버, 구글, Apple, Facebook) — Apple은 App Store 심사에 필요하므로 다음
