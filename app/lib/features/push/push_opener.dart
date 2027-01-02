import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/router.dart';
import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../core/auth/session.dart';
import '../../core/push/push_service.dart';
import '../meetup/meetup_repository.dart';
import '../meetup/participation_repository.dart';
import '../profile/profile_repository.dart';

final pushOpenerProvider = Provider<PushOpener>(PushOpener.new);

/// 누른 알림에 맞는 화면을 연다.
class PushOpener {
  PushOpener(this._ref);

  final Ref _ref;
  final _opened = <String>{};

  GoRouter get _router => _ref.read(routerProvider);

  /// 서버가 준 `screen`과 글 번호로만 정한다. 모르는 알림이면 내 모임이다.
  static String _target(PushMessage message) =>
      switch ((message.known, message.screen, message.meetupId)) {
        (true, 'MEETUP_DETAIL', final int id) => AppRoutes.meetup(id),
        (true, 'MEETUP_MANAGE', final int id) => AppRoutes.manage(id),
        _ => AppRoutes.myMeetupsOver,
      };

  /// [cold]면 꺼져 있던 앱을 켠 것이라 뒤로 갈 화면을 먼저 깐다.
  Future<void> open(PushMessage message, {bool cold = false}) async {
    if (message.id case final id? when !_opened.add(id)) return;
    final target = _target(message);
    if (message.seat) {
      if (cold) await _base(AppRoutes.find);
      return _show(target, message);
    }
    final gate = AppRoutes.pushOpen(member: message.memberId, to: target);
    switch (_ref.read(sessionStatusProvider)) {
      case SessionStatus.guest:
        unawaited(_router.push(AppRoutes.withFrom(AppRoutes.login, gate)));
      case SessionStatus.profileRequired:
        // 가입을 마치기 전에는 알림을 받지 않으므로 다른 회원의 것이다.
        await showOtherAccount();
      case SessionStatus.member:
        final me = _ref.read(myProfileProvider).value?.memberId;
        if (me != null && me != message.memberId) return showOtherAccount();
        if (cold) await _base(AppRoutes.myMeetups);
        if (me == null) {
          // 누구인지 확인한 뒤에 연다.
          unawaited(_router.push(gate));
        } else {
          _show(target, message);
        }
    }
  }

  void _show(String target, PushMessage message) {
    refresh(message);
    final now = _router.routerDelegate.currentConfiguration.last;
    final here =
        now.matchedLocation == target ||
        target == AppRoutes.myMeetupsOver &&
            now.matchedLocation == AppRoutes.myMeetups;
    if (!here) _router.push(target);
  }

  /// 바로 이어서 다른 화면을 얹을 수 있게 옮겨질 때까지 기다린다.
  Future<void> _base(String route) async {
    _router.go(route);
    await WidgetsBinding.instance.endOfFrame;
  }

  Future<void> showOtherAccount() async {
    final context =
        _router.routerDelegate.navigatorKey.currentState?.overlay?.context;
    if (context == null || !context.mounted) return;
    await showNoticeSheet(
      context,
      title: '다른 계정으로 받은 알림이에요',
      message: '알림을 받은 계정으로 로그인하면 볼 수 있어요',
    );
  }

  /// 이 알림을 보여줘도 되는지. 누구에게 온 것인지 모르면 보여주지 않는다.
  Future<bool> isMine(PushMessage message) async {
    if (_ref.read(sessionStatusProvider) != SessionStatus.member) return false;
    try {
      final me = await _ref.read(myProfileProvider.future);
      return me.memberId == message.memberId;
    } on Object {
      return false;
    }
  }

  /// 그 모임을 보여주는 화면만 새로 읽는다. 적는 중인 화면과 찾기 목록은 건드리지 않는다.
  void refresh(PushMessage message) {
    _ref.invalidate(myMeetupsProvider);
    if (message.meetupId case final id?) {
      _ref
        ..invalidate(meetupDetailProvider(id))
        ..invalidate(meetupManagementProvider(id));
    }
  }
}
