import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/auth/tokens.dart';
import 'package:minton_match/features/find/filter_bar.dart';
import 'package:minton_match/features/meetup/meetup_card.dart';
import 'package:minton_match/features/meetup/meetup_repository.dart';

import '../support/fake_api.dart';
import '../support/pump.dart';

const _list = 'GET /api/v1/meetups';
const _calendar = 'GET /api/v1/meetups/calendar';

Map<String, dynamic> _named(int id) =>
    meetupJson({'meetupId': id, 'placeName': '체육관$id'});

Future<TestApp> _open(
  WidgetTester tester, {
  Handler? list,
  Handler? calendar,
  Credentials? credentials,
  Map<String, Handler> handlers = const {},
}) => pumpApp(
  tester,
  credentials: credentials,
  handlers: {_list: ?list, _calendar: ?calendar, ...handlers},
);

Map<String, dynamic> _query(TestApp app, [String route = _list]) =>
    app.api.of(route).last.options.queryParameters;

/// 조건 줄의 버튼을 누른다. 하단 탭이나 목록의 같은 글자와 섞이지 않게 한다.
Future<void> _chip(WidgetTester tester, String label) async {
  final chip = find.descendant(
    of: find.byType(FilterBar),
    matching: find.text(label),
  );
  await tester.ensureVisible(chip);
  await tester.pumpAndSettle();
  await tester.tap(chip);
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('비회원도 글을 보고 상세를 연다', (tester) async {
    final app = await _open(
      tester,
      list: FakeApi.reply(200, pageJson([_named(1)])),
      handlers: {'GET /api/v1/meetups/1': FakeApi.reply(200, detailJson())},
    );
    expect(_query(app), isEmpty);
    expect(app.api.of(_list).single.token, isNull);
    expect(find.textContaining('내 급수('), findsNothing);
    await tester.tap(find.byType(MeetupCard));
    await tester.pumpAndSettle();
    expect(find.text('모집 글'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.byType(MeetupCard), findsOneWidget);
  });

  testWidgets('아래로 내리면 이어서 나오고 겹치는 글은 한 번만 보인다', (tester) async {
    final app = await _open(
      tester,
      list: (request) async =>
          switch (request.options.queryParameters['cursor']) {
            null => (
              200,
              pageJson([for (var i = 1; i <= 8; i++) _named(i)], 'a'),
            ),
            'a' => (200, pageJson([_named(8), _named(9)], 'b')),
            _ => (200, pageJson([_named(10)])),
          },
    );
    expect(app.api.of(_list), hasLength(1));
    await tester.scrollUntilVisible(
      find.text('은평구 체육관10'),
      300,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.pumpAndSettle();
    expect(app.api.of(_list), hasLength(3));
    expect(
      app.container.read(meetupListProvider).value!.items.map((m) => m.id),
      [for (var i = 1; i <= 10; i++) i],
    );
    expect(find.byType(CircularProgressIndicator), findsNothing);
  });

  testWidgets('이어서 불러오지 못하면 보던 목록을 두고 그 자리에서 다시 한다', (tester) async {
    var offline = true;
    await _open(
      tester,
      list: (request) async {
        if (request.options.queryParameters['cursor'] == null) {
          return (200, pageJson([_named(1)], 'a'));
        }
        if (offline) return FakeApi.offline()(request);
        return (200, pageJson([_named(2)]));
      },
    );
    expect(find.text('은평구 체육관1'), findsOneWidget);
    offline = false;
    await tapText(tester, '다시 불러오기');
    expect(find.text('은평구 체육관1'), findsOneWidget);
    expect(find.text('은평구 체육관2'), findsOneWidget);
  });

  testWidgets('이어 받을 자리가 틀리면 처음부터 다시 부른다', (tester) async {
    var first = 0;
    await _open(
      tester,
      list: (request) async {
        if (request.options.queryParameters['cursor'] == null) {
          return ++first == 1
              ? (200, pageJson([_named(1)], 'old'))
              : (200, pageJson([_named(2)]));
        }
        return FakeApi.error(400, 'INVALID_CURSOR', '다시')(request);
      },
    );
    expect(find.text('은평구 체육관2'), findsOneWidget);
    expect(find.text('은평구 체육관1'), findsNothing);
  });

  testWidgets('당기면 새로 불러오고, 실패해도 보던 목록이 남는다', (tester) async {
    final app = await _open(
      tester,
      list: FakeApi.reply(200, pageJson([_named(1)])),
    );
    app.api.handlers[_list] = FakeApi.offline();
    await tester.fling(find.byType(MeetupCard), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();
    expect(app.api.of(_list), hasLength(2));
    expect(find.textContaining('인터넷'), findsOneWidget);
    expect(find.text('은평구 체육관1'), findsOneWidget);
    app.api.handlers[_list] = FakeApi.reply(200, pageJson([_named(2)]));
    await tapText(tester, '다시 불러오기');
    expect(find.text('은평구 체육관2'), findsOneWidget);
    expect(find.textContaining('인터넷'), findsNothing);
  });

  testWidgets('글이 없으면 모임 열기를 안내하고, 조건이 있으면 지울 수 있다', (tester) async {
    final app = await _open(tester);
    expect(find.text('아직 열린 모임이 없어요'), findsOneWidget);
    expect(find.text('조건 모두 지우기'), findsNothing);
    expect(find.textContaining('알림'), findsNothing);

    await _chip(tester, '오늘');
    expect(find.text('조건에 맞는 모임이 아직 없어요'), findsOneWidget);
    await tapText(tester, '조건 모두 지우기');
    expect(find.text('아직 열린 모임이 없어요'), findsOneWidget);
    expect(_query(app), isEmpty);
  });

  testWidgets('날짜 조건을 한국 날짜로 보낸다', (tester) async {
    final app = await _open(tester);
    for (final (label, from, to) in [
      ('오늘', '2026-12-30', '2026-12-30'),
      ('내일', '2026-12-31', '2026-12-31'),
      ('이번 주말', '2027-01-02', '2027-01-03'),
    ]) {
      await _chip(tester, label);
      expect(_query(app), {'dateFrom': from, 'dateTo': to}, reason: label);
    }
    await _chip(tester, '이번 주말');
    expect(_query(app), isEmpty);
  });

  testWidgets('동네와 조건을 함께 보내고 달력은 날짜만 뺀다', (tester) async {
    final app = await _open(
      tester,
      calendar: FakeApi.reply(200, [
        {'date': '2026-12-31', 'count': 2},
      ]),
    );
    await _chip(tester, '오늘');
    await _chip(tester, '동네 선택');
    await tapText(tester, '은평구');
    await tapText(tester, '마포구');
    await tapText(tester, '모임 보기');
    expect(find.text('은평구 외 1곳'), findsOneWidget);
    // 여러 값은 이름을 반복해서 보낸다.
    expect(
      app.api.of(_list).last.options.uri.query,
      contains('areaCodes=11380&areaCodes=11440'),
    );

    await _chip(tester, '조건');
    await tapText(tester, '초심');
    await tapText(tester, '모임 게스트');
    await tapText(tester, '초보 환영');
    await tapText(tester, '모임 보기');
    expect(find.text('조건 3'), findsOneWidget);
    final conditions = {
      'areaCodes': ['11380', '11440'],
      'skillLevels': ['BEGINNER'],
      'type': 'CLUB_GUEST',
      'beginnerWelcome': true,
    };
    expect(_query(app), {
      ...conditions,
      'dateFrom': '2026-12-30',
      'dateTo': '2026-12-30',
    });

    final semantics = tester.ensureSemantics();
    await _chip(tester, '날짜 선택');
    expect(_query(app, _calendar), conditions);
    expect(find.bySemanticsLabel('12월 31일 목요일, 모임 2개'), findsOneWidget);
    semantics.dispose();
    await tester.tap(find.byTooltip('다음 달'));
    await tester.pumpAndSettle();
    await tapText(tester, '15');
    expect(find.text('01/15 (금)'), findsOneWidget);
    expect(_query(app)['dateFrom'], '2027-01-15');
  });

  testWidgets('조건을 빠르게 바꾸면 마지막 조건의 결과만 보인다', (tester) async {
    final slow = Completer<Reply>();
    final app = await _open(tester);
    app.api.handlers[_list] = (request) =>
        request.options.queryParameters['dateFrom'] == '2026-12-30'
        ? slow.future
        : FakeApi.reply(200, pageJson([_named(2)]))(request);
    await tester.tap(find.text('오늘'));
    await tester.pump();
    await tester.tap(find.text('내일'));
    await tester.pumpAndSettle();
    expect(find.text('은평구 체육관2'), findsOneWidget);
    slow.complete((200, pageJson([_named(1)])));
    await tester.pumpAndSettle();
    expect(find.text('은평구 체육관2'), findsOneWidget);
    expect(find.text('은평구 체육관1'), findsNothing);
  });

  testWidgets('이어서 불러오는 중에 조건을 바꿔도 새 목록이 이어진다', (tester) async {
    final slow = Completer<Reply>();
    final app = await _open(tester);
    app.api.handlers[_list] = (request) async {
      final query = request.options.queryParameters;
      final tomorrow = query['dateFrom'] == '2026-12-31';
      return switch (query['cursor']) {
        null => (200, pageJson([_named(tomorrow ? 3 : 1)], 'more')),
        _ when tomorrow => (200, pageJson([_named(4)])),
        _ => await slow.future,
      };
    };
    // 다음 쪽이 오지 않아 진행 표시가 계속 돌므로 pumpAndSettle을 쓰지 않는다.
    await tester.tap(find.text('오늘'));
    for (var i = 0; i < 5; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
    expect(find.text('은평구 체육관1'), findsOneWidget);
    await tester.tap(find.text('내일'));
    await tester.pumpAndSettle();
    expect(find.text('은평구 체육관4'), findsOneWidget);
    slow.complete((200, pageJson([_named(2)])));
    await tester.pumpAndSettle();
    expect(find.text('은평구 체육관3'), findsOneWidget);
    expect(find.text('은평구 체육관2'), findsNothing);
  });

  testWidgets('회원은 내 급수만 볼 수 있고 로그아웃하면 꺼진다', (tester) async {
    final app = await _open(tester, credentials: memberCredentials);
    expect(_query(app), isEmpty);
    await _chip(tester, '내 급수(C)만');
    expect(_query(app), {'onlyForMe': true});
    await app.container.read(sessionProvider.notifier).clear();
    await tester.pumpAndSettle();
    expect(_query(app), isEmpty);
    expect(app.api.of(_list).last.token, isNull);
    expect(find.textContaining('내 급수('), findsNothing);
  });

  testWidgets('내 급수를 바꾸면 목록을 새로 불러온다', (tester) async {
    final app = await _open(
      tester,
      credentials: memberCredentials,
      handlers: {
        'PATCH /api/v1/members/me/profile': FakeApi.reply(
          200,
          profileJson({'skillLevel': 'S'}),
        ),
      },
    );
    expect(app.api.of(_list), hasLength(1));
    await tapText(tester, '내 정보');
    await tapText(tester, '프로필 더 채우기');
    await tapText(tester, 'C');
    await tapText(tester, 'S 설명');
    await tapText(tester, '저장하기');
    await tapText(tester, '찾기');
    expect(app.api.of(_list), hasLength(2));
    expect(find.text('내 급수(S)만'), findsOneWidget);
  });

  testWidgets('작은 화면에서 글자를 키워도 조건 창이 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _open(tester, list: FakeApi.reply(200, pageJson([_named(1)])));
    for (final label in ['날짜 선택', '동네 선택', '조건']) {
      await _chip(tester, label);
      expect(tester.takeException(), isNull, reason: label);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
    }
  });
}
