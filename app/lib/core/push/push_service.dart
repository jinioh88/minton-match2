import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 알림을 받을 수 있는 상태.
enum PushPermission {
  /// Firebase 값이 없거나 아직 지원하지 않는 기기다. 알림에 관한 것을 보여주지 않는다.
  unavailable,
  granted,

  /// 기기의 권한 창을 띄울 수 있다.
  askable,

  /// 권한 창이 더 나오지 않는다. 기기 설정에서만 켤 수 있다.
  blocked;

  /// 꺼져 있지만 켤 수 있다.
  bool get off => this == askable || this == blocked;
}

/// 서버가 보낸 알림. 명세의 `PushMessage`.
@immutable
class PushMessage {
  const PushMessage({
    required this.id,
    required this.title,
    required this.body,
    required this.data,
  });

  static const _known = {
    'APPLICATION_RECEIVED',
    'APPLICATION_APPROVED',
    'APPLICATION_REJECTED',
    'PARTICIPANT_CANCELED',
    'PARTICIPANT_REMOVED',
    'MEETUP_UPDATED',
    'MEETUP_CANCELED',
    'MEETUP_REMINDER',
    _seat,
  };
  static const _seat = 'SEAT_AVAILABLE';

  /// 같은 알림을 두 번 열지 않으려고 쓴다.
  final String? id;
  final String title;
  final String body;

  /// 값은 모두 문자열로 온다.
  final Map<String, dynamic> data;

  bool get known => _known.contains(data['type']);

  /// 빈자리 알림. 누구나 볼 수 있는 글이라 받은 회원을 가리지 않는다.
  bool get seat => data['type'] == _seat;
  String? get screen => data['screen'] as String?;
  int? get meetupId => int.tryParse('${data['meetupId']}');
  int? get memberId => int.tryParse('${data['memberId']}');
}

/// 기기의 푸시. 테스트에서는 가짜로 바꾼다.
abstract interface class PushService {
  Future<PushPermission> permission();

  /// 기기의 권한 창을 띄운다.
  Future<PushPermission> ask();

  /// Firebase에 기기를 등록한다. 설치 ID를 다시 알려 주지 않으면 `null`이다.
  Future<String?> register();
  Future<void> unregister();

  /// 등록 값이 바뀌면 새 설치 ID가 온다.
  Stream<String> get registered;

  /// 꺼져 있던 앱을 켠 알림. 한 번만 준다.
  Future<PushMessage?> initialMessage();

  /// 뒤에 있던 앱을 부른 알림.
  Stream<PushMessage> get opened;

  /// 앱을 쓰는 중에 온 알림.
  Stream<PushMessage> get received;

  /// 기기에 남아 있는 알림을 지운다.
  Future<void> clearDelivered();
  Future<void> openSettings();
}

final pushServiceProvider = Provider<PushService>((ref) => const NoPush());

/// 푸시를 쓸 수 없을 때. 앱의 나머지는 그대로 동작한다.
class NoPush implements PushService {
  const NoPush();

  @override
  Future<PushPermission> permission() async => PushPermission.unavailable;

  @override
  Future<PushPermission> ask() async => PushPermission.unavailable;

  @override
  Future<String?> register() async => null;

  @override
  Future<void> unregister() async {}

  @override
  Stream<String> get registered => const Stream.empty();

  @override
  Future<PushMessage?> initialMessage() async => null;

  @override
  Stream<PushMessage> get opened => const Stream.empty();

  @override
  Stream<PushMessage> get received => const Stream.empty();

  @override
  Future<void> clearDelivered() async {}

  @override
  Future<void> openSettings() async {}
}
