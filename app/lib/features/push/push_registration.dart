import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/push/push_service.dart';
import '../auth/auth_repository.dart';

/// 알림을 받을 수 있는 상태. 회원이고 허용했을 때만 이 기기를 등록해 둔다.
final pushProvider = NotifierProvider<PushRegistration, PushPermission>(
  PushRegistration.new,
);

class PushRegistration extends Notifier<PushPermission> {
  /// 서버에 등록돼 있을 수 있는 설치 ID. 해제를 확인할 때까지 남겨 두고 다시 시도한다.
  static const _registeredKey = 'pushInstallationId';
  static const _guidedKey = 'pushGuideShown';

  /// 등록과 해제가 뒤섞이지 않도록 하나씩 차례로 한다.
  Future<void> _work = Future.value();

  Future<void>? _waiting;

  /// 이번에 앱을 켠 뒤 등록을 마친 설치 ID와 그때의 로그인.
  (String, int)? _sent;

  /// 서버가 이미 로그아웃했다고 답한 로그인. 다시 로그인할 때까지 보내지 않는다.
  int? _loggedOut;

  PushService get _service => ref.read(pushServiceProvider);
  ApiClient get _api => ref.read(apiClientProvider);
  int get _login => ref.read(logoutCountProvider);

  @override
  PushPermission build() {
    ref
      ..listen(
        sessionProvider.select((login) => login?.status),
        (_, _) => sync(),
      )
      ..listen(logoutCountProvider, (_, _) {
        // 앞사람에게 온 알림을 남기지 않는다. 등록을 기다리지 않고 바로 지운다.
        unawaited(_quietly(_service.clearDelivered));
        sync();
      });
    final changed = ref
        .watch(pushServiceProvider)
        .registered
        .listen((id) => _queue(() => _registered(id)));
    ref.onDispose(changed.cancel);
    Future.microtask(sync);
    return PushPermission.unavailable;
  }

  /// 기기의 권한과 로그인에 맞춰 등록하거나 해제한다.
  /// 아직 시작하지 않은 것이 있으면 그때 함께 확인한다.
  Future<void> sync() => _waiting ??= Future.microtask(
    () => _queue(() {
      _waiting = null;
      return _sync();
    }),
  );

  /// 기기의 권한 창을 띄우고, 허용했으면 등록한다.
  Future<PushPermission> ask() async {
    await _quietly(() async {
      final answer = await _service.ask();
      if (ref.mounted) state = answer;
    });
    unawaited(sync());
    return state;
  }

  Future<void> openSettings() => _quietly(_service.openSettings);

  /// 신청하거나 모임을 연 뒤 저절로 안내할지. 한 번만 `true`다.
  bool takeGuide() {
    final preferences = ref.read(sharedPreferencesProvider);
    if (!state.off || preferences.getBool(_guidedKey) == true) return false;
    unawaited(preferences.setBool(_guidedKey, true));
    return true;
  }

  Future<void> _queue(Future<void> Function() job) =>
      _work = _work.then((_) => ref.mounted ? _quietly(job) : null);

  /// 푸시가 실패해도 앱은 그대로 쓸 수 있다. 다음에 앱을 켜거나 돌아올 때 다시 한다.
  Future<void> _quietly(Future<void> Function() job) async {
    try {
      await job();
    } on Object catch (error) {
      debugPrint('푸시 처리 실패: ${error.runtimeType}');
    }
  }

  bool get _wanted =>
      state == PushPermission.granted &&
      ref.read(sessionStatusProvider) == SessionStatus.member &&
      _loggedOut != _login;

  Future<void> _sync() async {
    final permission = await _service.permission();
    if (!ref.mounted) return;
    state = permission;
    if (!_wanted) return _release();
    if (_sent?.$2 == _login) return;
    final id =
        await _service.register() ??
        ref.read(sharedPreferencesProvider).getString(_registeredKey);
    if (id != null && ref.mounted) await _registered(id);
  }

  Future<void> _registered(String id) async {
    final login = _login;
    if (_sent == (id, login)) return;
    // 답을 놓쳐도 나중에 해제할 수 있게 보내기 전에 적어 둔다.
    await ref.read(sharedPreferencesProvider).setString(_registeredKey, id);
    // 기다리는 사이에 로그아웃했거나 껐다.
    if (!ref.mounted) return;
    if (!_wanted) return _release();
    try {
      await _api.request(
        'POST',
        '/api/v1/members/me/devices',
        body: {
          'installationId': id,
          'platform': defaultTargetPlatform == TargetPlatform.iOS
              ? 'IOS'
              : 'ANDROID',
        },
      );
      _sent = (id, login);
    } on ApiException catch (error) {
      if (error.code == 'LOGGED_OUT') _loggedOut = login;
      rethrow;
    }
  }

  Future<void> _release() async {
    _sent = null;
    final preferences = ref.read(sharedPreferencesProvider);
    final id = preferences.getString(_registeredKey);
    if (id == null) return;
    // 서버에 닿지 못해도 이 기기가 받지 않게 먼저 끊는다.
    await _quietly(_service.unregister);
    if (!ref.mounted) return;
    await _api.request(
      'POST',
      '/api/v1/devices/unregister',
      body: {'installationId': id},
      authorized: false,
    );
    await preferences.remove(_registeredKey);
  }
}
