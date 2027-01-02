import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/components/app_button.dart';

import '../../support/fake_api.dart';
import '../../support/pump.dart';

const _detail = 'GET /api/v1/meetups/1';
const _participants = '$_detail/participants';
final _remove = 'POST /api/v1/participants/${'도윤'.hashCode}/remove';

Future<TestApp> _manage(
  WidgetTester tester, {
  Map<String, dynamic> detail = const {},
  Map<String, Handler> handlers = const {},
}) async {
  final app = await pumpApp(
    tester,
    credentials: memberCredentials,
    handlers: {
      _detail: FakeApi.reply(
        200,
        detailJson({
          'myEligibility': {'applicable': false, 'reason': 'HOST'},
          'pendingApplicationCount': 0,
          ...detail,
        }),
      ),
      '$_detail/applications': FakeApi.reply(200, <Object>[]),
      _participants: FakeApi.reply(200, [participantJson('도윤')]),
      _remove: FakeApi.reply(200, <String, Object>{}),
      ...handlers,
    },
  );
  app.container.read(routerProvider).go(AppRoutes.manage(1));
  await tester.pumpAndSettle();
  // 아래에 깔린 상세는 화면을 그리지 않아 응답을 따로 기다려야 한다.
  await tester.pump(const Duration(milliseconds: 1));
  await tester.pumpAndSettle();
  return app;
}

Future<void> _choose(WidgetTester tester) async {
  await tapText(tester, '내보내기');
  await tapText(tester, '연락이 되지 않아요');
  await tapText(tester, '내보내기');
}

/// 내가 신청하거나 참가한 글의 상세를 연다.
Future<TestApp> _mine(
  WidgetTester tester,
  Map<String, dynamic> detail, {
  Map<String, Handler> handlers = const {},
}) async {
  final app = await pumpApp(
    tester,
    credentials: memberCredentials,
    handlers: {
      _detail: FakeApi.reply(
        200,
        detailJson({
          'myEligibility': {'applicable': false, 'reason': 'REMOVED_BY_HOST'},
          ...detail,
        }),
      ),
      ...handlers,
    },
  );
  app.container.read(routerProvider).go(AppRoutes.meetup(1));
  await tester.pumpAndSettle();
  return app;
}

void main() {
  testWidgets('이유를 골라야 내보낼 수 있고, 내보낸 사람을 따로 보여준다', (tester) async {
    final app = await _manage(tester);
    await tapText(tester, '내보내기');
    expect(find.text('도윤 님을 내보낼까요?'), findsOneWidget);
    expect(find.textContaining('자리는 다시 열려요'), findsOneWidget);
    expect(
      tester
          .widget<AppButton>(find.widgetWithText(AppButton, '이유를 골라 주세요'))
          .onPressed,
      isNull,
    );
    await tapText(tester, '연락이 되지 않아요');
    app.api.handlers[_participants] = FakeApi.reply(200, [
      participantJson('도윤', status: 'REMOVED_BY_HOST', reason: 'NO_CONTACT'),
    ]);
    await tapText(tester, '내보내기');
    expect(app.api.of(_remove).single.body, {'reason': 'NO_CONTACT'});
    for (final text in ['도윤 님을 내보냈어요', '참가자 0명', '내보낸 사람 1명', '연락이 되지 않아요']) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    expect(find.text('늦은 취소'), findsNothing);
    expect(find.text('내보내기'), findsNothing);
  });

  testWidgets('마감한 모임은 안내가 다르고, 시작한 모임에는 버튼이 없다', (tester) async {
    await _manage(tester, detail: {'status': 'CLOSED'});
    await tapText(tester, '내보내기');
    expect(find.textContaining('모집이 마감돼 새 신청은 받을 수 없어요'), findsOneWidget);
    await tapText(tester, '그대로 두기');

    await _manage(tester, detail: {'startAt': '2026-12-30T02:00:00Z'});
    expect(find.text('참가자 1명'), findsOneWidget);
    expect(find.text('내보내기'), findsNothing);
  });

  testWidgets('상대가 먼저 취소했으면 이유를 알린다', (tester) async {
    await _manage(
      tester,
      handlers: {
        _remove: FakeApi.error(409, 'PARTICIPANT_NOT_JOINED', '이미 끝난 참가예요'),
      },
    );
    await _choose(tester);
    expect(find.text('내보내지 못했어요'), findsOneWidget);
    expect(find.text('이미 끝난 참가예요'), findsOneWidget);
  });

  testWidgets('답을 놓친 뒤에는 정말 내보내졌을 때만 성공으로 보여준다', (tester) async {
    for (final (status, done) in [
      ('REMOVED_BY_HOST', true),
      ('CANCELED', false),
    ]) {
      final app = await _manage(tester, handlers: {_remove: FakeApi.offline()});
      await _choose(tester);
      expect(find.text('인터넷 연결을 확인하고 다시 시도해 주세요'), findsOneWidget);
      app.api.handlers[_remove] = FakeApi.error(
        409,
        'PARTICIPANT_NOT_JOINED',
        '이미 끝난 참가예요',
      );
      app.api.handlers[_participants] = FakeApi.reply(200, [
        participantJson('도윤', status: status),
      ]);
      await _choose(tester);
      expect(
        find.text(done ? '도윤 님을 내보냈어요' : '내보내지 못했어요'),
        findsOneWidget,
        reason: status,
      );
    }
  });

  testWidgets('내보내진 사람은 이유를 보고 다시 신청할 수 없다', (tester) async {
    await _mine(tester, {
      'myApplication': applicationJson('APPROVED'),
      'myParticipation': participationJson(
        'REMOVED_BY_HOST',
        reason: 'PLAN_CHANGED',
      ),
    });
    expect(find.text('주최자가 참가를 취소했어요'), findsOneWidget);
    expect(find.text('이유: 모임 계획이 바뀌었어요. 내 취소나 노쇼 기록에는 남지 않아요'), findsOneWidget);
    expect(find.text('비슷한 모임 보기'), findsOneWidget);
    expect(find.text('신청하기'), findsNothing);
  });

  testWidgets('모르는 이유는 빼고, 모임이 취소되면 취소를 먼저 알린다', (tester) async {
    final record = {
      'myApplication': applicationJson('APPROVED'),
      'myParticipation': participationJson('REMOVED_BY_HOST', reason: 'NEW'),
    };
    await _mine(tester, record);
    expect(find.text('내 취소나 노쇼 기록에는 남지 않아요'), findsOneWidget);
    await _mine(tester, {...record, 'status': 'CANCELED'});
    expect(find.text('취소된 모임이에요'), findsOneWidget);
    expect(find.text('주최자가 참가를 취소했어요'), findsNothing);
  });

  testWidgets('신청한 뒤 바뀐 것을 신청할 때와 지금으로 보여준다', (tester) async {
    await _mine(tester, {
      'myApplication': applicationJson(
        'APPROVED',
        changed: ['START_AT', 'END_AT', 'AREA', 'FEE_WON', 'SOMETHING_NEW'],
      ),
      'myParticipation': participationJson('JOINED', exempt: true),
    });
    expect(find.text('참가가 확정됐어요'), findsOneWidget);
    for (final text in [
      '신청한 뒤 바뀌었어요',
      '전  수 12/30 10:00~12:00',
      '지금  목 12/31 14:00~17:00',
      '전  마포구 옛체육관',
      '지금  은평구 한빛체육관',
      '전  5,000원',
      '지금  8,000원',
    ]) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
  });

  testWidgets('바뀐 것이 없거나 떠난 사람에게는 보여주지 않는다', (tester) async {
    for (final detail in [
      {'myApplication': applicationJson('PENDING')},
      {
        'myApplication': applicationJson('REJECTED', changed: ['START_AT']),
      },
      {
        'myApplication': applicationJson('PENDING', changed: ['UNKNOWN']),
      },
    ]) {
      await _mine(tester, detail);
      expect(find.text('신청한 뒤 바뀌었어요'), findsNothing);
    }
  });

  testWidgets('바뀌기 전에 신청했으면 24시간 안에도 늦은 취소가 아니라고 안내한다', (tester) async {
    for (final (exempt, message) in [
      (true, '일시나 장소가 바뀐 모임이라 늦은 취소로 기록되지 않아요. 자리는 다른 사람에게 열려요'),
      (false, '시작까지 24시간이 남지 않아 늦은 취소로 기록돼요. 자리는 다른 사람에게 열려요'),
    ]) {
      await _mine(
        tester,
        {
          'myApplication': applicationJson(
            'APPROVED',
            changed: [exempt ? 'START_AT' : 'FEE_WON'],
          ),
          'myParticipation': participationJson(
            'JOINED',
            lateFrom: '2026-12-30T02:00:00Z',
            exempt: exempt,
          ),
        },
        handlers: {
          'DELETE /api/v1/meetups/1/participants/me': FakeApi.reply(200, {
            'lateCancellation': !exempt,
          }),
        },
      );
      await tapText(tester, '참가 취소');
      expect(find.text(message), findsOneWidget);
      await tapText(tester, '참가 취소하기');
      expect(
        find.text('참가를 취소했어요${exempt ? '' : '. 늦은 취소로 기록됐어요'}'),
        findsOneWidget,
      );
    }
  });

  testWidgets('내 모임에서도 바뀐 것과 내보내진 것이 보인다', (tester) async {
    Map<String, dynamic> item(
      int id,
      Map<String, dynamic> application,
      Map<String, dynamic>? participation,
    ) => {
      'meetup': meetupJson({'meetupId': id}),
      'roles': ['PARTICIPANT'],
      'myApplication': application,
      'myParticipation': ?participation,
    };
    final app = await pumpApp(
      tester,
      credentials: memberCredentials,
      handlers: {
        'GET /api/v1/members/me/meetups': FakeApi.reply(
          200,
          pageJson([
            item(
              1,
              applicationJson('APPROVED', changed: ['END_AT', 'PLACE_NAME']),
              participationJson('JOINED'),
            ),
            item(
              2,
              applicationJson('APPROVED'),
              participationJson('REMOVED_BY_HOST', reason: 'OTHER'),
            ),
          ]),
        ),
      },
    );
    app.container.read(routerProvider).go(AppRoutes.myMeetups);
    await tester.pumpAndSettle();
    expect(find.text('참가 확정'), findsOneWidget);
    expect(find.text('일시와 장소가 바뀌었어요'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('참가 제외됨'),
      200,
      scrollable: find.byType(Scrollable).last,
    );
    expect(find.text('참가 제외됨'), findsOneWidget);
  });
}
