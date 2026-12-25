# app

민턴매치 iOS와 Android 앱. Flutter로 만든다.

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

`config/local.json`은 커밋되지 않는다. Android 에뮬레이터에서 이 컴퓨터의 서버에 접속하려면 `API_BASE_URL`의 `localhost`를 `10.0.2.2`로 바꾼다. 앱에 넣은 값은 꺼내 볼 수 있으므로 서버용 비밀 키는 넣지 않는다.

## 테스트

```bash
dart format --output=none --set-exit-if-changed .
flutter analyze
flutter test
flutter test integration_test -d <기기 ID>       # 기기 필요
```

## 폴더

| 위치 | 내용 |
|---|---|
| `lib/app/` | 앱 시작, 화면 이동, 테마 |
| `lib/core/` | 설정, API 연결 |
| `lib/components/` | 여러 화면이 함께 쓰는 컴포넌트 |
| `lib/features/` | 기능별 화면과 상태 |

색상과 크기는 `minton_design_tokens` 패키지(`../shared/design-tokens/dist/flutter`)의 값을 쓴다. Material 위젯은 `package:material_ui/material_ui.dart`에서 가져온다.
