import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/app_config.dart';
import '../../core/auth/session.dart';
import '../../core/auth/tokens.dart';
import 'social_login.dart';

final sharedPreferencesProvider = Provider<SharedPreferences>(
  (ref) => throw UnimplementedError('앱을 시작할 때 넣는다'),
);

final authRepositoryProvider = Provider<AuthRepository>(AuthRepository.new);

/// 약관에 동의하기 전까지만 쓰는 가입 토큰. 기기에 저장하지 않는다.
final signupTokenProvider = NotifierProvider<SignupToken, String?>(
  SignupToken.new,
);

class SignupToken extends Notifier<String?> {
  @override
  String? build() => null;

  void set(String? token) => state = token;
}

enum LoginOutcome { cancelled, signupRequired, profileRequired, member }

class AuthRepository {
  AuthRepository(this._ref);

  static const _lastProviderKey = 'lastLoginProvider';
  static const _kakao = 'KAKAO';

  final Ref _ref;

  ApiClient get _api => _ref.read(apiClientProvider);
  Session get _session => _ref.read(sessionProvider.notifier);
  SharedPreferences get _preferences => _ref.read(sharedPreferencesProvider);

  bool get lastUsedKakao => _preferences.getString(_lastProviderKey) == _kakao;

  Future<LoginOutcome> loginWithKakao() async {
    final providerToken = await _ref.read(kakaoLoginProvider).signIn();
    if (providerToken == null) return LoginOutcome.cancelled;

    final json = await _api.request(
      'POST',
      '/api/v1/auth/social-login',
      body: {'provider': _kakao, 'providerAccessToken': providerToken},
      authorized: false,
    ) as Map<String, dynamic>;
    if (json['result'] == 'SIGNUP_REQUIRED') {
      _ref
          .read(signupTokenProvider.notifier)
          .set(json['signupToken'] as String);
      return LoginOutcome.signupRequired;
    }
    final status = await _saveLogin(json);
    return status == MemberStatus.active
        ? LoginOutcome.member
        : LoginOutcome.profileRequired;
  }

  /// 만 14세 확인과 약관 동의를 보내 회원을 만든다.
  Future<void> signUp() async {
    final json = await _api.request(
      'POST',
      '/api/v1/auth/signup',
      body: {
        'signupToken': _ref.read(signupTokenProvider),
        'ageConfirmed': true,
        // 개인정보 처리방침은 동의받지 않고 링크로 안내한다.
        'agreedTerms': const [
          {'type': 'TERMS_OF_SERVICE', 'version': AppConfig.termsVersion},
        ],
      },
      authorized: false,
    ) as Map<String, dynamic>;
    await _saveLogin(json);
    _ref.read(signupTokenProvider.notifier).set(null);
  }

  Future<MemberStatus> _saveLogin(Map<String, dynamic> json) async {
    final member = json['member'] as Map<String, dynamic>;
    final tokens = json['tokens'] as Map<String, dynamic>;
    final status = MemberStatus.fromApi(member['status'] as String);
    await _session.save(
      Credentials(
        accessToken: tokens['accessToken'] as String,
        refreshToken: tokens['refreshToken'] as String,
        status: status,
      ),
    );
    await _preferences.setString(_lastProviderKey, _kakao);
    return status;
  }

  /// 모든 기기에서 로그아웃한다. 서버에 닿지 못하면 로그인 상태를 유지하고 오류를 낸다.
  Future<void> logout() async {
    try {
      await _api.request('POST', '/api/v1/auth/logout');
    } on ApiException catch (error) {
      // 이미 만료된 로그인이면 기기에서만 지우면 된다.
      if (error.status != 401) rethrow;
    }
    await _session.clear();
    try {
      await _ref.read(kakaoLoginProvider).signOut();
    } on Object {
      // 카카오 쪽 로그아웃이 실패해도 우리 서비스에서는 로그아웃됐다.
    }
  }
}
