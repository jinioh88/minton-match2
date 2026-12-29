# 0003. 소셜 로그인 5종과 자체 토큰

- 상태: 제안
- 날짜: 2026-12-22 (2026-12-29 갱신: 관리자 계정 분리, 이용자 웹 로그인 추가)

## 배경

카카오, 네이버, 구글, Apple, Facebook만 제공하고 일반 로그인은 두지 않는다.

## 결정

1. 앱과 웹이 제공사에서 받은 토큰을 서버로 보내고, 서버가 우리 앱에 발급된 것인지 확인한다.
2. **제공사의 회원 번호로만** 사용자를 구분한다. 이메일은 받지 않는다.
3. 서버가 짧게 쓰는 접근 토큰과 교체되는 갱신 토큰을 발급한다. 갱신 토큰은 해시로 저장한다.
4. 앱은 기기의 보안 저장소에, 웹(이용자와 관리자)은 스크립트가 읽을 수 없는 쿠키에 토큰을 보관한다.
5. 관리자 계정은 이용자의 소셜 로그인과 따로 둔다(사용자 결정). **로그인 방법과 만들 수 있는 사람은 미정이며**, S20을 개발하기 전에 정한다.
6. 개발은 카카오와 Apple부터 하고 구글, 네이버, Facebook을 이어서 붙인다.

## 제공사별 조건

2026-12-22에 공식 문서에서 확인했다.

| 제공사 | 확인한 내용 |
|---|---|
| 카카오 | [닉네임은 기본 제공, 이메일은 비즈 앱 필요](http://developers.kakao.com/docs/ko/kakaologin/utilize). 탈퇴하면 [연결 끊기를 호출하고 정보를 삭제](http://developers.kakao.com/docs/ko/kakaologin/common)해야 함 |
| Apple | 다른 소셜 로그인을 쓰면 [개인정보를 적게 받는 로그인](https://developer.apple.com/app-store/review/guidelines/)도 필요하며 Apple 로그인으로 충족. 탈퇴하면 [토큰을 해지](https://developer.apple.com/support/offering-account-deletion-in-your-app)해야 함. 한국 개발자는 Services ID를 새로 등록할 때 서버 알림 주소가 필요함 |
| 구글 | 앱의 신원 확인이 필요함. [민감한 권한은 추가 심사](https://support.google.com/cloud/answer/13464321)가 있으므로 요청하지 않음 |
| Facebook | [기본 프로필은 심사 없이 요청 가능](https://developers.facebook.com/docs/facebook-login/overview). [데이터 삭제 요청 주소나 안내 페이지](https://developers.facebook.com/docs/development/create-an-app/app-dashboard/data-deletion-callback)가 필요함. 사업자 인증이 필요한지는 확인하지 못함 |
| 네이버 | 문서에 접속하지 못해 **미확인**. 출시 전 검수가 필요한지 직접 확인해야 함 |

## 결과

- 이메일을 받지 않아 심사와 개인정보 부담이 줄지만, 이메일로 계정을 찾아줄 수는 없다. 계정 연결(S28)로 보완한다.
- 앱 심사에는 [심사자가 쓸 계정](https://developer.apple.com/app-store/review/guidelines/)이 필요하다. 일반 로그인이 없으므로 심사용으로 제한된 로그인 방법을 출시 전에 정한다.
