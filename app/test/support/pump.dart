import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/app/minton_app.dart';
import 'package:minton_match/core/auth/tokens.dart';
import 'package:minton_match/core/push/push_service.dart';

import 'fake_api.dart';

/// 가짜 서버로 앱 전체를 띄운다. 회원 프로필은 정하지 않으면 기본값으로 답한다.
Future<TestApp> pumpApp(
  WidgetTester tester, {
  Map<String, Handler> handlers = const {},
  Credentials? credentials,
  FakeKakao? kakao,
  Map<String, Object> preferences = const {},
  DateTime Function()? clock,
  PushService push = const NoPush(),
}) async {
  // 다른 것에 가려진 버튼을 누르면 실패하게 한다.
  WidgetController.hitTestWarningShouldBeFatal = true;
  final app = await TestApp.create(
    handlers: {
      'GET /api/v1/members/me': FakeApi.reply(200, profileJson()),
      'GET /api/v1/meetups': FakeApi.reply(200, pageJson([])),
      'GET /api/v1/meetups/calendar': FakeApi.reply(200, <Object>[]),
      'GET /api/v1/members/me/meetups': FakeApi.reply(200, pageJson([])),
      ...handlers,
    },
    credentials: credentials,
    kakao: kakao,
    preferences: preferences,
    clock: clock,
    push: push,
  );
  addTearDown(app.container.dispose);
  // 한 테스트에서 여러 번 띄울 때 앞의 앱이 남지 않게 한다.
  await tester.pumpWidget(const SizedBox());
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: app.container,
      child: const MintonApp(),
    ),
  );
  await tester.pumpAndSettle();
  return app;
}

/// 작은 화면에서 글자를 두 배로 키운다.
void useSmallScreen(WidgetTester tester, {double textScale = 2}) {
  tester.view.physicalSize = const Size(320, 568);
  tester.view.devicePixelRatio = 1;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
}

/// 보이는 곳까지 스크롤해 누른다.
Future<void> tapText(WidgetTester tester, String text) async {
  final finder = find.text(text).last;
  await tester.ensureVisible(finder);
  await tester.pumpAndSettle();
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Finder field(String label) => find
    .byWidgetPredicate((widget) => widget is EditableText)
    .at(_fieldIndex(label));

int _fieldIndex(String label) => const [
  '닉네임',
  '구력 (년)',
  '구력 (개월)',
  '레슨 기간 (년)',
  '레슨 기간 (개월)',
  '소개',
].indexOf(label);

Future<void> enter(WidgetTester tester, String label, String text) async {
  await tester.ensureVisible(field(label));
  await tester.enterText(field(label), text);
  await tester.pump(const Duration(milliseconds: 500));
  await tester.pumpAndSettle();
}
