import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/auth/tokens.dart';

import '../support/fake_api.dart';
import '../support/pump.dart';

const _mine = 'GET /api/v1/members/me/meetups';

Map<String, dynamic> _item(
  int id, {
  String? application,
  String? participation,
  int? pending,
  Map<String, dynamic> meetup = const {},
}) => {
  'meetup': meetupJson({
    'meetupId': id,
    'placeName': '체육관$id',
    'forMe': true,
    ...meetup,
  }),
  'roles': [
    if (pending != null) 'HOST',
    if (application != null) 'APPLICANT',
    if (participation != null) 'PARTICIPANT',
  ],
  if (application != null) 'myApplication': applicationJson(application),
  if (participation != null)
    'myParticipation': participationJson(participation),
  'pendingApplicationCount': pending,
};

Finder _tab(String label) =>
    find.descendant(of: find.byType(NavigationBar), matching: find.text(label));

Future<TestApp> _open(
  WidgetTester tester,
  Handler handler, {
  Map<String, Handler> handlers = const {},
}) async {
  final app = await pumpApp(
    tester,
    credentials: memberCredentials,
    handlers: {_mine: handler, ...handlers},
  );
  await tester.tap(_tab('내 모임'));
  await tester.pumpAndSettle();
  return app;
}

void main() {
  testWidgets('카드마다 내 상태만 보여준다', (tester) async {
    tester.view.physicalSize = const Size(1200, 6000);
    addTearDown(tester.view.reset);
    await _open(
      tester,
      FakeApi.reply(
        200,
        pageJson([
          _item(1, pending: 3),
          _item(2, application: 'PENDING'),
          _item(3, application: 'APPROVED', participation: 'JOINED'),
          _item(4, application: 'REJECTED', participation: 'CANCELED'),
          _item(5, application: 'CANCELED_BY_HOST'),
        ]),
      ),
    );
    for (final text in ['확인할 신청 3건', '승인 대기', '참가 확정', '함께하지 못해요', '취소된 모임']) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    expect(find.text('내 급수 자리'), findsNothing);
  });

  testWidgets('예정과 지난 모임을 따로 부른다', (tester) async {
    final app = await _open(
      tester,
      (request) async => (
        200,
        pageJson([
          if (request.options.queryParameters['when'] == 'PAST')
            _item(
              9,
              application: 'APPROVED',
              participation: 'JOINED',
              meetup: {
                'startAt': '2026-12-20T05:00:00Z',
                'endAt': '2026-12-20T08:00:00Z',
              },
            ),
        ]),
      ),
    );
    expect(find.text('예정된 모임이 없어요'), findsOneWidget);
    await tapText(tester, '지난');
    expect(find.text('참가한 모임'), findsOneWidget);
    expect(
      [for (final r in app.api.of(_mine)) r.options.queryParameters['when']],
      ['UPCOMING', 'PAST'],
    );
  });

  testWidgets('이어서 불러오고 같은 모임은 한 번만 나온다', (tester) async {
    tester.view.physicalSize = const Size(1200, 6000);
    addTearDown(tester.view.reset);
    final app = await _open(tester, (request) async {
      final next = request.options.queryParameters['cursor'] == 'n';
      return (
        200,
        next
            ? pageJson([
                _item(1, application: 'PENDING'),
                _item(2, application: 'PENDING'),
              ])
            : pageJson([_item(1, application: 'PENDING')], 'n'),
      );
    });
    expect(find.text('은평구 체육관1'), findsOneWidget);
    expect(find.text('은평구 체육관2'), findsOneWidget);
    expect(app.api.of(_mine), hasLength(2));
  });

  testWidgets('이어서 불러오지 못하면 보던 목록은 남는다', (tester) async {
    tester.view.physicalSize = const Size(1200, 6000);
    addTearDown(tester.view.reset);
    final app = await _open(
      tester,
      (request) => request.options.queryParameters.containsKey('cursor')
          ? FakeApi.offline()(request)
          : FakeApi.reply(
              200,
              pageJson([_item(1, application: 'PENDING')], 'n'),
            )(request),
    );
    expect(find.text('은평구 체육관1'), findsOneWidget);
    app.api.handlers[_mine] = FakeApi.reply(
      200,
      pageJson([_item(2, application: 'PENDING')]),
    );
    await tapText(tester, '다시 불러오기');
    expect(find.text('은평구 체육관1'), findsOneWidget);
    expect(find.text('은평구 체육관2'), findsOneWidget);
  });

  testWidgets('탭을 다시 열거나 앱으로 돌아오면 새로 읽는다', (tester) async {
    var status = 'PENDING';
    await _open(
      tester,
      (_) async => (200, pageJson([_item(1, application: status)])),
    );
    expect(find.text('승인 대기'), findsOneWidget);

    status = 'REJECTED';
    await tester.tap(_tab('찾기'));
    await tester.pumpAndSettle();
    await tester.tap(_tab('내 모임'));
    await tester.pumpAndSettle();
    expect(find.text('함께하지 못해요'), findsOneWidget);

    status = 'EXPIRED';
    for (final state in [
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      tester.binding.handleAppLifecycleStateChanged(state);
    }
    await tester.pumpAndSettle();
    expect(find.text('기간이 지났어요'), findsOneWidget);
  });

  testWidgets('신청한 모임은 상세로, 연 모임은 관리로 가고 뒤로 오면 내 모임이다', (tester) async {
    tester.view.physicalSize = const Size(1200, 6000);
    addTearDown(tester.view.reset);
    await _open(
      tester,
      FakeApi.reply(
        200,
        pageJson([_item(1, application: 'PENDING'), _item(2, pending: 0)]),
      ),
      handlers: {
        'GET /api/v1/meetups/1': FakeApi.reply(
          200,
          detailJson({'myApplication': applicationJson('PENDING')}),
        ),
        'GET /api/v1/meetups/2': FakeApi.reply(
          200,
          detailJson({'meetupId': 2, 'pendingApplicationCount': 0}),
        ),
        'GET /api/v1/meetups/2/applications': FakeApi.reply(200, <Object>[]),
        'GET /api/v1/meetups/2/participants': FakeApi.reply(200, <Object>[]),
      },
    );
    await tapText(tester, '은평구 체육관1');
    expect(find.text('승인을 기다리고 있어요'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tapText(tester, '은평구 체육관2');
    expect(find.text('모임 관리'), findsOneWidget);
    await tapText(tester, '모집 글 보기');
    await tapText(tester, '모임 관리');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('예정'), findsOneWidget);
  });

  testWidgets('다른 회원으로 로그인하면 앞사람의 모임이 보이지 않는다', (tester) async {
    final app = await _open(
      tester,
      FakeApi.reply(200, pageJson([_item(1, application: 'PENDING')])),
    );
    expect(find.text('은평구 체육관1'), findsOneWidget);
    await tester.tap(_tab('찾기'));
    await tester.pumpAndSettle();

    final session = app.container.read(sessionProvider.notifier);
    await session.clear();
    await session.save(
      const Credentials(
        accessToken: 'access-2',
        refreshToken: 'refresh-2',
        status: MemberStatus.active,
      ),
    );
    await tester.pumpAndSettle();
    // 새 목록이 늦게 와도 앞사람의 것을 보여주지 않는다.
    app.api.handlers[_mine] = (_) async {
      await Future<void>.delayed(const Duration(seconds: 1));
      return (200, pageJson([_item(2, application: 'PENDING')]));
    };
    await tester.tap(_tab('내 모임'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.text('은평구 체육관1'), findsNothing);
    await tester.pumpAndSettle();
    expect(find.text('은평구 체육관2'), findsOneWidget);
  });

  testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _open(tester, FakeApi.reply(200, pageJson([_item(1, pending: 3)])));
    expect(tester.takeException(), isNull);
  });
}
