import 'package:flutter/foundation.dart';

/// 실행할 때 `--dart-define-from-file`로 넣은 설정.
/// 앱에 넣은 값은 누구나 꺼내 볼 수 있으므로 비밀 값을 두지 않는다.
abstract final class AppConfig {
  static const apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://localhost:8080',
  );

  static const kakaoNativeAppKey = String.fromEnvironment(
    'KAKAO_NATIVE_APP_KEY',
  );

  /// 약관 문서의 주소. 웹의 W07 화면이다. 비어 있으면 준비 중이라고 알린다.
  static const termsUrl = String.fromEnvironment('TERMS_URL');
  static const privacyUrl = String.fromEnvironment('PRIVACY_URL');

  /// 푸시를 받는 Firebase 프로젝트. 비어 있으면 푸시만 꺼진다.
  static const firebaseProjectId = String.fromEnvironment(
    'FIREBASE_PROJECT_ID',
  );
  static const firebaseSenderId = String.fromEnvironment('FIREBASE_SENDER_ID');
  static const firebaseAndroidAppId = String.fromEnvironment(
    'FIREBASE_ANDROID_APP_ID',
  );
  static const firebaseAndroidApiKey = String.fromEnvironment(
    'FIREBASE_ANDROID_API_KEY',
  );
  static const firebaseIosAppId = String.fromEnvironment('FIREBASE_IOS_APP_ID');
  static const firebaseIosApiKey = String.fromEnvironment(
    'FIREBASE_IOS_API_KEY',
  );

  /// 동의받는 이용약관의 판. 시행일을 적는다. 기본값은 개발용이다.
  static const termsVersion = String.fromEnvironment(
    'TERMS_VERSION',
    defaultValue: '2026-12-01',
  );

  /// 선택 정보 안내문의 판. 안내문을 바꾸면 함께 바꾼다.
  static const optionalInfoVersion = String.fromEnvironment(
    'OPTIONAL_INFO_VERSION',
    defaultValue: '2026-12-01',
  );

  /// 출시용 빌드가 암호화하지 않은 주소로 토큰을 보내지 않게 막는다.
  static void validate({
    String baseUrl = apiBaseUrl,
    bool isRelease = kReleaseMode,
  }) {
    if (isRelease && !baseUrl.startsWith('https://')) {
      throw StateError('출시용 빌드의 API_BASE_URL은 https여야 한다');
    }
  }
}
