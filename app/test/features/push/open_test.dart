import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show BackButton;
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/push/push_service.dart';

import '../../support/fake_api.dart';
import '../../support/fake_push.dart';
import '../../support/pump.dart';

const _detail = 'GET /api/v1/meetups/1';
const _mine = 'GET /api/v1/members/me/meetups';
const _me = 'GET /api/v1/members/me';
const _other = '다른 계정으로 받은 알림이에요';

Future<TestApp> _app(
  WidgetTester tester,
  FakePush push, {
  bool member = true,
  Map<String, Handler> handlers = const {},
}) => pumpApp(
  tester,
  credentials: member ? memberCredentials : null,
  push: push,
  handlers: {
    _detail: FakeApi.reply(200, detailJson()),
    '$_detail/applications': FakeApi.reply(200, <Object>[]),
    '$_detail/participants': FakeApi.reply(200, <Object>[]),
    'POST /api/v1/members/me/devices': FakeApi.reply(200, <String, Object>{}),
    'POST /api/v1/devices/unregister': FakeApi.reply(204),
    'POST /api/v1/auth/social-login': FakeApi.reply(200, {
      'result': 'LOGGED_IN',
      'member': {'memberId': 1, 'status': 'ACTIVE'},
      'tokens': {'accessToken': 'a', 'refreshToken': 'r'},
    }),
    ...handlers,
  },
);

FakePush _push([PushMessage? initial]) =>
    FakePush(PushPermission.granted)..initial = initial;

/// 아래에 깔린 화면의 응답까지 기다린다.
Future<void> _settle(WidgetTester tester) async {
  await tester.pumpAndSettle();
  await tester.pump(const Duration(milliseconds: 1));
  await tester.pumpAndSettle();
}

Future<void> _tap(
  WidgetTester tester,
  FakePush push,
  PushMessage message,
) async {
  push.tap(message);
  await _settle(tester);
}

Future<void> _back(WidgetTester tester) async {
  await tester.tap(find.byType(BackButton).last);
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('종류마다 맞는 화면을 보던 화면 위에 연다', (tester) async {
    for (final (type, screen, title) in [
      ('APPLICATION_RECEIVED', 'MEETUP_MANAGE', '모임 관리'),
      ('PARTICIPANT_CANCELED', 'MEETUP_MANAGE', '모임 관리'),
      ('MEETUP_REMINDER', 'MEETUP_MANAGE', '모임 관리'),
      ('MEETUP_REMINDER', 'MEETUP_DETAIL', '모집 글'),
      ('APPLICATION_APPROVED', 'MEETUP_DETAIL', '모집 글'),
      ('APPLICATION_REJECTED', 'MEETUP_DETAIL', '모집 글'),
      ('PARTICIPANT_REMOVED', 'MEETUP_DETAIL', '모집 글'),
      ('MEETUP_UPDATED', 'MEETUP_DETAIL', '모집 글'),
      ('MEETUP_CANCELED', 'MEETUP_DETAIL', '모집 글'),
      ('SEAT_AVAILABLE', 'MEETUP_DETAIL', '모집 글'),
      ('SOMETHING_NEW', 'MEETUP_DETAIL', '내 모임'),
      ('MEETUP_UPDATED', 'SOMETHING_NEW', '내 모임'),
    ]) {
      final push = _push();
      await _app(tester, push);
      await tapText(tester, '내 정보');
      await _tap(tester, push, pushMessage(type, screen: screen));
      expect(find.text(title), findsWidgets, reason: '$type $screen');
      await _back(tester);
      expect(find.text('로그아웃'), findsOneWidget, reason: '$type $screen');
    }
  });

  testWidgets('꺼져 있을 때는 내 모임이나 찾기 위에 연다', (tester) async {
    for (final (type, base) in [
      ('APPLICATION_APPROVED', AppRoutes.myMeetups),
      ('SEAT_AVAILABLE', AppRoutes.find),
    ]) {
      final app = await _app(tester, _push(pushMessage(type)));
      await _settle(tester);
      expect(find.text('모집 글'), findsOneWidget, reason: type);
      await _back(tester);
      final now = app.container.read(routerProvider).routerDelegate;
      expect(now.currentConfiguration.uri.path, base, reason: type);
    }
  });

  testWidgets('같은 알림으로 두 번 열지 않고, 보고 있으면 새로 읽기만 한다', (tester) async {
    final push = _push();
    final app = await _app(tester, push);
    final message = pushMessage('APPLICATION_APPROVED');
    await _tap(tester, push, message);
    await _tap(tester, push, message);
    final read = app.api.of(_detail).length;
    await _tap(tester, push, pushMessage('MEETUP_UPDATED'));
    expect(app.api.of(_detail), hasLength(read + 1));
    await _back(tester);
    expect(find.text('모임 찾기'), findsOneWidget);
  });

  testWidgets('로그아웃했으면 같은 회원으로 로그인했을 때만 연다', (tester) async {
    for (final (memberId, opened) in [(1, true), (2, false)]) {
      final push = _push();
      await _app(
        tester,
        push,
        member: false,
        handlers: {
          _me: FakeApi.reply(200, profileJson({'memberId': memberId})),
        },
      );
      await _tap(tester, push, pushMessage('APPLICATION_APPROVED'));
      await tapText(tester, '카카오 로그인');
      await _settle(tester);
      expect(
        find.text('모집 글'),
        opened ? findsOneWidget : findsNothing,
        reason: '$memberId',
      );
      expect(find.text(_other), opened ? findsNothing : findsOneWidget);
      if (!opened) await tapText(tester, '확인했어요');
    }
  });

  testWidgets('다른 회원의 알림은 열지 않고, 빈자리는 누구나 연다', (tester) async {
    final push = _push();
    await _app(tester, push);
    await _tap(tester, push, pushMessage('MEETUP_UPDATED', memberId: '2'));
    expect(find.text(_other), findsOneWidget);
    expect(find.text('모집 글'), findsNothing);
    await tapText(tester, '확인했어요');

    for (final member in [true, false]) {
      final push = _push();
      await _app(tester, push, member: member);
      await _tap(tester, push, pushMessage('SEAT_AVAILABLE', memberId: '2'));
      expect(find.text('모집 글'), findsOneWidget, reason: '$member');
    }
  });

  testWidgets('내 번호를 아직 모르면 확인한 뒤에 연다', (tester) async {
    for (final memberId in ['1', '2']) {
      final app = await _app(
        tester,
        _push(pushMessage('MEETUP_UPDATED', memberId: memberId)),
        handlers: {_me: FakeApi.offline()},
      );
      await _settle(tester);
      expect(find.text('모집 글'), findsNothing);
      app.api.handlers[_me] = FakeApi.reply(200, profileJson());
      await tapText(tester, '다시 불러오기');
      await _settle(tester);
      final mine = memberId == '1';
      expect(find.text('모집 글'), mine ? findsOneWidget : findsNothing);
      expect(find.text(_other), mine ? findsNothing : findsOneWidget);
      if (!mine) await tapText(tester, '확인했어요');
    }
  });

  testWidgets('없어진 글이면 찾을 수 없다고 알린다', (tester) async {
    final push = _push();
    await _app(
      tester,
      push,
      handlers: {
        _detail: FakeApi.error(404, 'MEETUP_NOT_FOUND', '모임을 찾을 수 없어요'),
      },
    );
    await _tap(tester, push, pushMessage('MEETUP_CANCELED'));
    expect(find.text('모임을 찾을 수 없어요'), findsOneWidget);
  });

  testWidgets('적던 내용은 알림을 열었다가 돌아와도 남는다', (tester) async {
    final push = _push();
    await _app(tester, push);
    await tapText(tester, '모임 열기');
    await tester.enterText(find.byType(EditableText).first, '적던체육관');
    for (final message in [
      pushMessage('APPLICATION_RECEIVED', screen: 'MEETUP_MANAGE'),
      pushMessage('SOMETHING_NEW'),
    ]) {
      push.receive(message);
      await tester.pumpAndSettle();
      expect(find.text('적던체육관'), findsOneWidget);
      await tapText(tester, '보기');
      await _settle(tester);
      expect(find.text('적던체육관'), findsNothing);
      await _back(tester);
      expect(find.text('적던체육관'), findsOneWidget);
    }
  });

  testWidgets('쓰는 중에 온 알림은 배너로 보여주고 보던 내용만 새로 읽는다', (tester) async {
    final push = _push();
    final app = await _app(tester, push);
    app.container.read(routerProvider).go(AppRoutes.meetup(1));
    await _settle(tester);
    final read = app.api.of(_detail).length;
    push.receive(pushMessage('MEETUP_UPDATED', title: '일시가 바뀌었어요'));
    await tester.pumpAndSettle();
    expect(find.text('일시가 바뀌었어요'), findsOneWidget);
    expect(find.text('목 12/31 14:00 한빛체육관'), findsOneWidget);
    expect(app.api.of(_detail), hasLength(read + 1));

    // 새 알림이 오면 바뀌고, 그때부터 8초를 센다.
    await tester.pump(const Duration(seconds: 5));
    push.receive(pushMessage('APPLICATION_APPROVED'));
    await tester.pumpAndSettle();
    expect(find.text('일시가 바뀌었어요'), findsNothing);
    await tester.pump(const Duration(seconds: 5));
    expect(find.text('승인됐어요'), findsOneWidget);
    await tester.pump(const Duration(seconds: 4));
    expect(find.text('승인됐어요'), findsNothing);
  });

  testWidgets('배너를 닫을 수 있고, 낭독기를 쓰면 저절로 사라지지 않는다', (tester) async {
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(accessibleNavigation: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    final push = _push();
    await _app(tester, push);
    push.receive(pushMessage('APPLICATION_APPROVED'));
    await tester.pumpAndSettle();
    await tester.pump(const Duration(seconds: 30));
    expect(find.text('승인됐어요'), findsOneWidget);
    await tapText(tester, '닫기');
    expect(find.text('승인됐어요'), findsNothing);
  });

  testWidgets('낭독기가 배너의 제목과 본문을 바로 읽고, 버튼은 따로 누른다', (tester) async {
    final semantics = tester.ensureSemantics();
    final push = _push();
    await _app(tester, push);
    push.receive(pushMessage('APPLICATION_APPROVED'));
    await tester.pumpAndSettle();
    expect(
      tester.getSemantics(find.text('승인됐어요')),
      isSemantics(label: '승인됐어요\n목 12/31 14:00 한빛체육관', isLiveRegion: true),
    );
    for (final label in ['닫기', '보기']) {
      expect(
        tester.getSemantics(find.text(label)),
        isSemantics(label: label, isButton: true, hasTapAction: true),
      );
    }
    semantics.dispose();
  });

  testWidgets('다른 회원의 알림은 배너로도 보여주지 않는다', (tester) async {
    final push = _push();
    final app = await _app(tester, push);
    push.receive(pushMessage('APPLICATION_APPROVED', memberId: '2'));
    await tester.pumpAndSettle();
    expect(find.text('승인됐어요'), findsNothing);

    // 로그아웃하면 떠 있던 배너도 사라진다.
    push.receive(pushMessage('APPLICATION_APPROVED'));
    await tester.pumpAndSettle();
    expect(find.text('승인됐어요'), findsOneWidget);
    await app.container.read(sessionProvider.notifier).clear();
    await tester.pumpAndSettle();
    expect(find.text('승인됐어요'), findsNothing);
  });

  testWidgets('작은 화면에서 글자를 키워도 배너가 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    final push = _push();
    await _app(tester, push);
    push.receive(
      pushMessage(
        'MEETUP_UPDATED',
        title: '모임의 일시와 장소가 바뀌었어요',
        body: '목 12/31 14:00~17:00 은평구 한빛다목적실내체육관으로 바뀌었어요. 눌러서 확인해 주세요',
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    await tapText(tester, '보기');
    await _settle(tester);
    expect(find.text('모집 글'), findsOneWidget);
  });

  testWidgets('내 모임을 보고 있으면 목록을 새로 읽는다', (tester) async {
    final push = _push();
    final app = await _app(tester, push);
    await tapText(tester, '내 모임');
    await _settle(tester);
    final read = app.api.of(_mine).length;
    push.receive(pushMessage('APPLICATION_APPROVED'));
    await tester.pumpAndSettle();
    expect(app.api.of(_mine).length, greaterThan(read));
  });
}
