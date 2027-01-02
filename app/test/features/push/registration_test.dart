import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/push/push_service.dart';

import '../../support/fake_api.dart';
import '../../support/fake_push.dart';
import '../../support/pump.dart';

const _register = 'POST /api/v1/members/me/devices';
const _unregister = 'POST /api/v1/devices/unregister';
const _detail = 'GET /api/v1/meetups/1';

Future<TestApp> _app(
  WidgetTester tester,
  FakePush push, {
  bool member = true,
  Map<String, Handler> handlers = const {},
  Map<String, Object> preferences = const {},
}) => pumpApp(
  tester,
  credentials: member ? memberCredentials : null,
  push: push,
  preferences: preferences,
  handlers: {
    _register: FakeApi.reply(200, <String, Object>{}),
    _unregister: FakeApi.reply(204),
    'POST /api/v1/auth/logout': FakeApi.reply(204),
    ...handlers,
  },
);

Future<void> _resume(WidgetTester tester) async {
  for (final state in [
    AppLifecycleState.inactive,
    AppLifecycleState.hidden,
    AppLifecycleState.inactive,
    AppLifecycleState.resumed,
  ]) {
    tester.binding.handleAppLifecycleStateChanged(state);
  }
  await tester.pumpAndSettle();
}

Session _session(TestApp app) => app.container.read(sessionProvider.notifier);

void main() {
  testWidgets('허용하기 전이나 비회원이면 기기를 등록하지 않는다', (tester) async {
    final off = FakePush();
    var app = await _app(tester, off);
    expect(off.calls, isNot(contains('register')));
    expect(app.api.of(_register), isEmpty);

    final guest = FakePush(PushPermission.granted);
    app = await _app(tester, guest, member: false);
    expect(guest.calls, isNot(contains('register')));
  });

  testWidgets('허용했으면 등록하고, 값이 바뀌면 다시 등록한다', (tester) async {
    final push = FakePush(PushPermission.granted);
    final app = await _app(tester, push);
    expect(app.api.of(_register).single.body, {
      'installationId': 'device-1',
      'platform': 'ANDROID',
    });
    // 같은 값은 다시 보내지 않는다.
    push.changeId('device-1');
    await _resume(tester);
    expect(app.api.of(_register), hasLength(1));
    push.changeId('device-2');
    await tester.pumpAndSettle();
    expect(app.api.of(_register).last.body['installationId'], 'device-2');
  });

  testWidgets('기기 설정에서 끄고 돌아오면 해제하고, 켜면 다시 등록한다', (tester) async {
    final push = FakePush(PushPermission.granted);
    final app = await _app(tester, push);
    push.status = PushPermission.blocked;
    await _resume(tester);
    expect(push.calls, contains('unregister'));
    final sent = app.api.of(_unregister).single;
    expect(sent.body, {'installationId': 'device-1'});
    expect(sent.token, isNull);
    push.status = PushPermission.granted;
    await _resume(tester);
    expect(app.api.of(_register), hasLength(2));
  });

  testWidgets('로그아웃하거나 로그인이 풀리면 해제하고 와 있던 알림을 지운다', (tester) async {
    final push = FakePush(PushPermission.granted);
    final app = await _app(tester, push);
    await tapText(tester, '내 정보');
    await tapText(tester, '로그아웃');
    await tapText(tester, '로그아웃하기');
    expect(push.calls, containsAll(['clear', 'unregister']));
    expect(app.api.of(_unregister), hasLength(1));

    // 다시 로그인하면 등록하고, 저절로 풀려도 해제한다.
    await _session(app).save(memberCredentials);
    await tester.pumpAndSettle();
    expect(app.api.of(_register), hasLength(2));
    await _session(app).clear();
    await tester.pumpAndSettle();
    expect(app.api.of(_unregister), hasLength(2));
  });

  testWidgets('해제하지 못했으면 돌아올 때나 다음에 켤 때 다시 한다', (tester) async {
    final push = FakePush(PushPermission.granted);
    final app = await _app(
      tester,
      push,
      handlers: {_unregister: FakeApi.offline()},
    );
    await _session(app).clear();
    await tester.pumpAndSettle();
    expect(app.api.of(_unregister), hasLength(1));
    app.api.handlers[_unregister] = FakeApi.reply(204);
    await _resume(tester);
    expect(app.api.of(_unregister), hasLength(2));
    await _resume(tester);
    expect(app.api.of(_unregister), hasLength(2));

    final next = await _app(
      tester,
      FakePush(PushPermission.granted),
      member: false,
      preferences: {'pushInstallationId': 'device-old'},
    );
    expect(next.api.of(_unregister).single.body, {
      'installationId': 'device-old',
    });
  });

  testWidgets('로그아웃하는 사이 보내던 등록은 끝난 뒤 해제한다', (tester) async {
    final answer = Completer<Reply>();
    final app = await _app(
      tester,
      FakePush(PushPermission.granted),
      handlers: {_register: (_) => answer.future},
    );
    await _session(app).clear();
    await tester.pumpAndSettle();
    expect(app.api.of(_unregister), isEmpty);
    answer.complete((200, <String, Object>{}));
    await tester.pumpAndSettle();
    expect(app.api.requests.last.route, _unregister);
  });

  testWidgets('서버가 로그아웃됐다고 하면 다시 로그인할 때까지 보내지 않는다', (tester) async {
    final app = await _app(
      tester,
      FakePush(PushPermission.granted),
      handlers: {
        _register: FakeApi.error(401, 'LOGGED_OUT', '다시 로그인해 주세요'),
        'POST /api/v1/auth/token': FakeApi.reply(200, {
          'accessToken': 'access-2',
          'refreshToken': 'refresh-2',
        }),
      },
    );
    final before = app.api.of(_register).length;
    await _resume(tester);
    await _resume(tester);
    expect(app.api.of(_register), hasLength(before));

    app.api.handlers[_register] = FakeApi.reply(200, <String, Object>{});
    await _session(app).clear();
    await _session(app).save(memberCredentials);
    await tester.pumpAndSettle();
    expect(app.api.of(_register), hasLength(before + 1));
  });

  testWidgets('등록하지 못하면 앱은 그대로 쓰고 돌아올 때 다시 한다', (tester) async {
    final app = await _app(
      tester,
      FakePush(PushPermission.granted),
      handlers: {_register: FakeApi.offline()},
    );
    expect(find.text('모임 찾기'), findsOneWidget);
    app.api.handlers[_register] = FakeApi.reply(200, <String, Object>{});
    await _resume(tester);
    expect(app.api.of(_register), hasLength(2));
  });

  group('알림 안내', () {
    Future<TestApp> apply(
      WidgetTester tester,
      FakePush push, {
      Map<String, Object> preferences = const {},
    }) async {
      final app = await _app(
        tester,
        push,
        preferences: preferences,
        handlers: {
          _detail: FakeApi.reply(200, detailJson()),
          'POST /api/v1/meetups/1/applications': FakeApi.reply(
            201,
            <String, Object>{},
          ),
        },
      );
      app.container.read(routerProvider).go(AppRoutes.meetup(1));
      await tester.pumpAndSettle();
      await tapText(tester, '신청하기');
      await tapText(tester, '신청 보내기');
      return app;
    }

    testWidgets('처음 신청한 뒤 한 번만 저절로 나온다', (tester) async {
      final push = FakePush();
      await apply(tester, push);
      expect(find.text('신청 결과를 알려 드릴까요?'), findsOneWidget);
      expect(find.text('내 급수(C)와 선호 동네에 빈자리가 났을 때'), findsOneWidget);
      await tapText(tester, '나중에');
      expect(find.text('모집 글'), findsOneWidget);
      expect(push.calls, isNot(contains('ask')));

      await apply(tester, FakePush(), preferences: {'pushGuideShown': true});
      expect(find.text('신청 결과를 알려 드릴까요?'), findsNothing);
      expect(find.text('모집 글'), findsOneWidget);
    });

    testWidgets('허용했거나 푸시를 쓸 수 없으면 나오지 않는다', (tester) async {
      for (final status in [
        PushPermission.granted,
        PushPermission.unavailable,
      ]) {
        await apply(tester, FakePush(status));
        expect(find.text('신청 결과를 알려 드릴까요?'), findsNothing);
      }
    });

    testWidgets('허용하면 등록하고 보던 화면으로 돌아간다', (tester) async {
      final app = await apply(tester, FakePush());
      await tapText(tester, '알림 받기');
      expect(find.text('알림을 켰어요'), findsOneWidget);
      expect(find.text('모집 글'), findsOneWidget);
      expect(app.api.of(_register), hasLength(1));
    });

    testWidgets('거절하면 어디서 켜는지 알린다', (tester) async {
      await apply(tester, FakePush()..answer = PushPermission.blocked);
      await tapText(tester, '알림 받기');
      expect(find.text('내 정보에서 다시 켤 수 있어요'), findsOneWidget);
      expect(find.text('모집 글'), findsOneWidget);
    });

    testWidgets('권한 창이 없으면 기기 설정을 열고, 켜고 돌아오면 바로 바뀐다', (tester) async {
      final push = FakePush(PushPermission.blocked);
      await _app(tester, push);
      await tapText(tester, '내 정보');
      expect(find.text('꺼져 있어요. 결과는 내 모임에서 볼 수 있어요'), findsOneWidget);
      await tapText(tester, '알림 받기');
      expect(find.text('알림을 받을까요?'), findsOneWidget);
      await tapText(tester, '기기 설정 열기');
      expect(push.calls, contains('settings'));
      push.status = PushPermission.granted;
      await _resume(tester);
      expect(find.text('알림을 받을까요?'), findsNothing);
      expect(find.text('켜져 있어요'), findsOneWidget);
    });

    testWidgets('푸시를 쓸 수 없으면 내 정보와 찾기에 아무것도 나오지 않는다', (tester) async {
      await _app(tester, FakePush(PushPermission.unavailable));
      expect(find.text('빈자리 알림 받기'), findsNothing);
      await tapText(tester, '내 정보');
      expect(find.textContaining('알림'), findsNothing);
    });

    testWidgets('찾기에 글이 없으면 프로필 조건으로 알려 준다고 안내한다', (tester) async {
      await _app(tester, FakePush());
      expect(
        find.text('내 급수(C)와 선호 동네(은평구, 고양시 덕양구)에 자리가 나면 알려 드릴 수 있어요'),
        findsOneWidget,
      );
      await tapText(tester, '빈자리 알림 받기');
      expect(find.text('빈자리가 나면 알려 드릴까요?'), findsOneWidget);
      await tapText(tester, '알림 받기');
      expect(
        find.text('내 급수(C)와 선호 동네(은평구, 고양시 덕양구)에 자리가 나면 알려 드려요'),
        findsOneWidget,
      );
      expect(find.text('빈자리 알림 받기'), findsNothing);
    });

    testWidgets('비회원은 로그인한 뒤 안내가 나오고 찾기로 돌아온다', (tester) async {
      await _app(
        tester,
        FakePush(),
        member: false,
        handlers: {
          'POST /api/v1/auth/social-login': FakeApi.reply(200, {
            'result': 'LOGGED_IN',
            'member': {'memberId': 1, 'status': 'ACTIVE'},
            'tokens': {'accessToken': 'a', 'refreshToken': 'r'},
          }),
        },
      );
      expect(find.text('가입하면 내 급수와 동네에 자리가 날 때 알려 드려요'), findsOneWidget);
      await tapText(tester, '빈자리 알림 받기');
      await tapText(tester, '카카오 로그인');
      expect(find.text('빈자리가 나면 알려 드릴까요?'), findsOneWidget);
      await tapText(tester, '나중에');
      expect(find.text('모임 찾기'), findsOneWidget);
    });

    testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
      useSmallScreen(tester);
      await _app(tester, FakePush());
      await tapText(tester, '빈자리 알림 받기');
      expect(tester.takeException(), isNull);
    });
  });
}
