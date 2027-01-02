import 'dart:async';

import 'package:minton_match/core/push/push_service.dart';

/// 기기의 푸시를 흉내 낸다.
class FakePush implements PushService {
  FakePush([this.status = PushPermission.askable]);

  PushPermission status;

  /// 권한 창에서 고를 답.
  PushPermission answer = PushPermission.granted;
  String? installationId = 'device-1';

  /// 꺼져 있던 앱을 켠 알림.
  PushMessage? initial;

  /// 부른 순서. `register`, `unregister`, `clear`, `ask`, `settings`
  final calls = <String>[];

  final _registered = StreamController<String>.broadcast();
  final _opened = StreamController<PushMessage>.broadcast();
  final _received = StreamController<PushMessage>.broadcast();

  void changeId(String id) => _registered.add(id);
  void tap(PushMessage message) => _opened.add(message);
  void receive(PushMessage message) => _received.add(message);

  @override
  Future<PushPermission> permission() async => status;

  @override
  Future<PushPermission> ask() async {
    calls.add('ask');
    return status = answer;
  }

  @override
  Future<String?> register() async {
    calls.add('register');
    return installationId;
  }

  @override
  Future<void> unregister() async => calls.add('unregister');

  @override
  Stream<String> get registered => _registered.stream;

  @override
  Future<PushMessage?> initialMessage() async => initial;

  @override
  Stream<PushMessage> get opened => _opened.stream;

  @override
  Stream<PushMessage> get received => _received.stream;

  @override
  Future<void> clearDelivered() async => calls.add('clear');

  @override
  Future<void> openSettings() async => calls.add('settings');
}

var _next = 0;

/// 서버가 보내는 모양의 알림. 받는 회원은 1번이다.
PushMessage pushMessage(
  String type, {
  String? screen = 'MEETUP_DETAIL',
  String meetupId = '1',
  String memberId = '1',
  String title = '승인됐어요',
  String body = '목 12/31 14:00 한빛체육관',
}) => PushMessage(
  id: 'message-${_next++}',
  title: title,
  body: body,
  data: {
    'type': type,
    'screen': ?screen,
    'meetupId': meetupId,
    'memberId': memberId,
  },
);
