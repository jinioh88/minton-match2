import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/auth/tokens.dart';
import 'profile.dart';

/// 내 프로필. 로그인한 회원이 바뀌면 다시 읽는다.
final myProfileProvider = AsyncNotifierProvider<MyProfile, Profile>(
  MyProfile.new,
);

class MyProfile extends AsyncNotifier<Profile> {
  @override
  Future<Profile> build() async {
    ref.watch(sessionStatusProvider);
    final json = await ref
        .watch(apiClientProvider)
        .request('GET', '/api/v1/members/me');
    return Profile.fromJson(json! as Map<String, dynamic>);
  }

  Future<void> change(Map<String, dynamic> changes) async {
    final json = await ref
        .read(apiClientProvider)
        .request('PATCH', '/api/v1/members/me/profile', body: changes);
    state = AsyncData(Profile.fromJson(json! as Map<String, dynamic>));
  }
}

final profileRepositoryProvider = Provider<ProfileRepository>(
  ProfileRepository.new,
);

class ProfileRepository {
  ProfileRepository(this._ref);

  final Ref _ref;

  ApiClient get _api => _ref.read(apiClientProvider);

  /// 쓸 수 없으면 이유를 돌려준다.
  Future<String?> checkNickname(String nickname) async {
    final json = await _api.request(
      'GET',
      '/api/v1/members/nickname-availability',
      query: {'nickname': nickname},
    ) as Map<String, dynamic>;
    if (json['available'] as bool) return null;
    return json['reason'] == 'DUPLICATED'
        ? '이미 쓰는 닉네임이에요'
        : '한글, 영문, 숫자로 2~$maxNicknameLength자까지 쓸 수 있어요';
  }

  /// 프로필을 보내 가입을 마친다.
  Future<void> complete(ProfileInput input) async {
    final session = _ref.read(sessionProvider.notifier);
    try {
      final json = await _api.request(
        'POST',
        '/api/v1/members/me/profile',
        body: input.toCreateJson(),
      ) as Map<String, dynamic>;
      await session.save(
        session.current!.copyWith(
          accessToken: json['accessToken'] as String,
          status: MemberStatus.active,
        ),
      );
    } on ApiException catch (error) {
      if (error.code != 'PROFILE_ALREADY_COMPLETED') rethrow;
      // 지난번 응답을 받지 못했거나 다른 기기에서 마쳤다. 회원 상태가 담긴 토큰을 새로 받는다.
      await _api.refresh();
      await session.save(
        session.current!.copyWith(status: MemberStatus.active),
      );
    }
  }
}
