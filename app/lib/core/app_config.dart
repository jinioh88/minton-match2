/// 실행할 때 `--dart-define-from-file`로 넣은 설정.
/// 앱에 넣은 값은 누구나 꺼내 볼 수 있으므로 비밀 값을 두지 않는다.
abstract final class AppConfig {
  static const apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://localhost:8080',
  );
}
