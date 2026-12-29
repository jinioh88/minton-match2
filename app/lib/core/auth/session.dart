import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'credential_storage.dart';
import 'tokens.dart';

enum SessionStatus { guest, profileRequired, member }

final credentialStorageProvider = Provider<CredentialStorage>(
  (ref) => throw UnimplementedError('앱을 시작할 때 넣는다'),
);

/// 앱을 시작할 때 저장소에서 읽은 로그인 정보.
final initialCredentialsProvider = Provider<Credentials?>((ref) => null);

/// 지금의 로그인 정보. `null`이면 비회원이다.
final sessionProvider = NotifierProvider<Session, Credentials?>(Session.new);

final sessionStatusProvider = Provider<SessionStatus>(
  (ref) => switch (ref.watch(sessionProvider)?.status) {
    null => SessionStatus.guest,
    MemberStatus.profileRequired => SessionStatus.profileRequired,
    MemberStatus.active => SessionStatus.member,
  },
);

class Session extends Notifier<Credentials?> {
  @override
  Credentials? build() => ref.read(initialCredentialsProvider);

  Credentials? get current => state;

  Future<void> save(Credentials credentials) async {
    // 쓰는 동안 다른 요청이 옛 토큰을 쓰지 않도록 상태를 먼저 바꾼다.
    state = credentials;
    await ref.read(credentialStorageProvider).write(credentials);
  }

  Future<void> clear() async {
    state = null;
    await ref.read(credentialStorageProvider).delete();
  }
}
