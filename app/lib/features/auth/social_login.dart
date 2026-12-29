import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:kakao_flutter_sdk_user/kakao_flutter_sdk_user.dart';

import '../../core/app_config.dart';

/// 제공사에서 토큰을 받는 곳.
abstract interface class SocialLogin {
  /// 이용자가 취소하면 `null`.
  Future<String?> signIn();

  Future<void> signOut();
}

final kakaoLoginProvider = Provider<SocialLogin>((ref) => KakaoLogin());

class KakaoLogin implements SocialLogin {
  Future<void>? _initializing;

  Future<void> _initialize() {
    if (AppConfig.kakaoNativeAppKey.isEmpty) {
      throw StateError('KAKAO_NATIVE_APP_KEY 설정이 없다');
    }
    return _initializing ??= KakaoSdk.init(
      nativeAppKey: AppConfig.kakaoNativeAppKey,
    );
  }

  @override
  Future<String?> signIn() async {
    await _initialize();
    try {
      return (await _requestToken()).accessToken;
    } on Object catch (error) {
      if (_isCancel(error)) return null;
      rethrow;
    }
  }

  Future<OAuthToken> _requestToken() async {
    if (await isKakaoTalkInstalled()) {
      try {
        return await UserApi.instance.loginWithKakaoTalk();
      } on Object catch (error) {
        // 카카오톡에 연결된 계정이 없으면 카카오계정으로 이어간다. 취소는 그대로 끝낸다.
        if (_isCancel(error)) rethrow;
      }
    }
    return UserApi.instance.loginWithKakaoAccount();
  }

  bool _isCancel(Object error) =>
      (error is PlatformException && error.code == 'CANCELED') ||
      (error is KakaoClientException &&
          error.reason == ClientErrorCause.cancelled) ||
      (error is KakaoAuthException &&
          error.error == AuthErrorCause.accessDenied);

  @override
  Future<void> signOut() async {
    if (AppConfig.kakaoNativeAppKey.isEmpty) return;
    await _initialize();
    await UserApi.instance.logout();
  }
}
