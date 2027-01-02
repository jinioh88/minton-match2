# app

민턴트립 iOS와 Android 앱. Flutter로 만든다.

## 준비

- Flutter 3.50.4
- iOS: Xcode (iOS 16 이상)
- Android: Android Studio와 Android SDK (Android 8.0 이상)

`flutter doctor`로 설치 상태를 확인한다.

## 실행

`app/` 폴더에서 실행한다.

```bash
flutter pub get
cp config/local.example.json config/local.json   # 처음 한 번
flutter devices                                  # 켜진 시뮬레이터와 에뮬레이터 확인
flutter run -d <기기 ID> --dart-define-from-file=config/local.json
```

`config/local.json`은 커밋되지 않는다. Android 에뮬레이터에서 이 컴퓨터의 서버에 접속하려면 `adb reverse tcp:8080 tcp:8080`을 한 번 실행한다. 약관 문서를 열려면 `tcp:3000`도 같은 방법으로 연결한다.

| 설정 | 내용 |
|---|---|
| `API_BASE_URL` | 백엔드 주소. 출시용 빌드는 `https`만 받는다 |
| `KAKAO_NATIVE_APP_KEY` | 카카오 네이티브 앱 키. 로그인 뒤 돌아올 URL 스킴도 빌드할 때 이 값으로 만든다. 비어 있으면 카카오 로그인이 동작하지 않는다 |
| `FIREBASE_PROJECT_ID`, `FIREBASE_SENDER_ID` | 푸시를 받는 Firebase 프로젝트. 기기별 값까지 네 개가 모두 있어야 푸시가 켜진다. 하나라도 비어 있으면 **푸시만 꺼지고** 앱은 그대로 동작한다. `google-services.json`은 필요 없다 |
| `FIREBASE_ANDROID_APP_ID`, `FIREBASE_ANDROID_API_KEY` | Firebase에 더한 Android 앱의 값 |
| `FIREBASE_IOS_APP_ID`, `FIREBASE_IOS_API_KEY` | Firebase에 더한 iOS 앱의 값. Apple 개발자 프로그램에 가입하기 전에는 비워 둔다 |
| `TERMS_URL`, `PRIVACY_URL` | 약관 문서 주소. 웹의 `/terms`와 `/privacy`다. 개발할 때는 `../web`의 서버를 켜 둔다. 비어 있으면 `준비 중`으로 보인다 |
| `TERMS_VERSION` | 동의받는 이용약관의 시행일 |
| `OPTIONAL_INFO_VERSION` | 선택 정보 안내문의 시행일. 프로필 수정 화면의 안내문을 바꾸면 함께 바꾼다 |

앱에 넣은 값은 꺼내 볼 수 있으므로 서버용 비밀 키는 넣지 않는다.

## 테스트

```bash
dart format --output=none --set-exit-if-changed .
flutter analyze
flutter test
```

통합 테스트는 가짜 카카오 서버와 실제 백엔드에 연결한다. 터미널을 나눠 차례로 실행한다.

```bash
dart run tool/fake_kakao.dart
cd ../api && SOCIAL_KAKAO_BASEURL=http://localhost:18080 ./gradlew bootRun --args='--spring.profiles.active=local'
flutter test integration_test -d <기기 ID> --dart-define-from-file=config/local.json
```

실제 카카오로 로그인할 때는 `SOCIAL_KAKAO_BASEURL` 없이 백엔드를 띄운다.

통합 테스트는 한 번에 한 기기씩 돌린다. 동시에 돌리면 `build/test`의 임시 파일이 충돌해 실패한다.

## 폴더

| 위치 | 내용 |
|---|---|
| `lib/app/` | 앱 시작, 화면 이동, 테마 |
| `lib/core/` | 설정, API 연결 |
| `lib/components/` | 여러 화면이 함께 쓰는 컴포넌트 |
| `lib/features/` | 기능별 화면과 상태 |

색상과 크기는 `minton_design_tokens` 패키지(`../shared/design-tokens/dist/flutter`)의 값을 쓴다. Material 위젯은 `package:material_ui/material_ui.dart`에서 가져온다.
