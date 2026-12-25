# 요청 (app)

| 번호 | 날짜 | 받는 곳 | 내용 | 상태 |
|---|---|---|---|---|
| R1 | 2026-12-22 | 공통 | 앱이 디자인 값을 복사하지 않고 가져다 쓰도록 `shared/design-tokens`를 Flutter 패키지로 만들어 주세요. 사용자가 이 방식을 승인함. Flutter는 패키지의 `lib/` 폴더에 있는 파일만 불러올 수 있어 지금의 `dist/tokens.dart`는 쓸 수 없음. 제안: `build.mjs`가 `dist/flutter/lib/tokens.dart`를 만들고, `dist/flutter/pubspec.yaml`(이름 `minton_design_tokens`, Flutter 의존성만)을 추가. 기존 `dist/tokens.dart`는 없애고 디자인 토큰 README와 루트 `CLAUDE.md`의 경로 설명도 확인. 글꼴 파일은 앱에 넣으므로 패키지에 필요 없음 | 반영됨 (2026-12-22). `shared/design-tokens/dist/flutter` |
| R2 | 2026-12-22 | 공통 | 이용약관과 개인정보 처리방침이 S01 전에 필요함. 사용자는 공통 세션이 진행할 것으로 봄. 앱의 약관 동의 화면(A04)에서 열 주소도 필요함. [web의 요청](../../web/docs/requests.md) R2와 같은 내용 | 대기 |
