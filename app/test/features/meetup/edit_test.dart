import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/core/auth/session.dart';

import '../../support/fake_api.dart';
import '../../support/pump.dart';

const _detail = 'GET /api/v1/meetups/1';
const _save = 'PATCH /api/v1/meetups/1';

/// B~C 4명 중 2명을 승인했고, 확보한 인원은 A 1명이다.
Map<String, dynamic> _mine([Map<String, dynamic> changes = const {}]) =>
    detailJson({
      'version': 3,
      'slots': [
        {...slotJson('C', 'B', 4, seatsLeft: 2), 'slotId': 41},
        {...slotJson('BEGINNER', 'D', 2), 'slotId': 42},
      ],
      'composition': [
        {'skillLevel': 'A', 'count': 1},
        {'skillLevel': 'C', 'count': 3},
      ],
      'reservedMembers': [
        {'skillLevel': 'A', 'count': 1},
      ],
      'myEligibility': {'applicable': false, 'reason': 'HOST'},
      'pendingApplicationCount': 1,
      ...changes,
    });

Future<TestApp> _open(
  WidgetTester tester, {
  Map<String, dynamic> detail = const {},
  Map<String, Handler> handlers = const {},
}) async {
  final app = await pumpApp(
    tester,
    credentials: memberCredentials,
    handlers: {
      _detail: FakeApi.reply(200, _mine(detail)),
      '$_detail/applications': FakeApi.reply(200, [applicantJson()]),
      '$_detail/participants': FakeApi.reply(200, [participantJson('도윤')]),
      _save: FakeApi.reply(200, _mine()),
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

Future<void> _edit(WidgetTester tester) => tapText(tester, '모집 글 수정');

Future<void> _enter(WidgetTester tester, int index, String text) async {
  final field = find.byType(EditableText).at(index);
  await tester.ensureVisible(field);
  await tester.enterText(field, text);
  await tester.pumpAndSettle();
}

Future<void> _toLast(WidgetTester tester) async {
  await tapText(tester, '다음');
  await tapText(tester, '다음');
}

void main() {
  testWidgets('지금 글로 채워지고, 바꾸지 않으면 저장하지 않는다', (tester) async {
    final app = await _open(tester);
    await _edit(tester);
    for (final text in ['12월 31일 (목)', '14:00', '17:00', '은평구', '한빛체육관']) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    await tapText(tester, '다음');
    expect(find.text('이미 2명을 승인했어요. 승인한 사람이 있어 지울 수 없어요'), findsOneWidget);
    expect(find.text('삭제'), findsOneWidget);
    await tapText(tester, '다음');
    expect(find.text('8000'), findsOneWidget);
    expect(find.text('실내화만 챙겨 오세요'), findsOneWidget);
    // 미리보기에는 이미 참가한 사람도 들어간다.
    expect(find.text('B~C 2자리 · D~초심 2자리'), findsOneWidget);

    await tapText(tester, '수정하기');
    expect(find.text('바꾼 내용이 없어요'), findsOneWidget);
    expect(app.api.of(_save), isEmpty);

    // 바꾼 것이 없으면 묻지 않고 나간다.
    for (var i = 0; i < 3; i++) {
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
    }
    expect(find.text('모임 관리'), findsOneWidget);
  });

  testWidgets('자정을 넘기는 모임, 무료, 적지 않은 참가비도 그대로 채운다', (tester) async {
    for (final (fee, shown) in [(0, '개인 · 무료'), (null, '개인 · 참가비 미입력')]) {
      final app = await _open(
        tester,
        detail: {
          'startAt': '2026-12-31T13:00:00Z',
          'endAt': '2026-12-31T16:30:00Z',
          'feeWon': fee,
        },
      );
      await _edit(tester);
      expect(find.text('다음 날 01:30'), findsOneWidget);
      await _toLast(tester);
      expect(find.text(shown), findsOneWidget);
      await tapText(tester, '수정하기');
      expect(find.text('바꾼 내용이 없어요'), findsOneWidget);
      expect(app.api.of(_save), isEmpty);
    }
  });

  testWidgets('바뀐 항목만 보내고, 장소가 바뀌면 먼저 확인받는다', (tester) async {
    final app = await _open(tester);
    await _edit(tester);
    await _enter(tester, 0, '새빛체육관');
    await _toLast(tester);
    await _enter(tester, 0, '');
    await _enter(tester, 1, '');
    await tapText(tester, '수정하기');
    expect(find.text('장소를 바꿀까요?'), findsOneWidget);
    expect(find.textContaining('기다리는 신청자 1명과 참가자 2명에게 알려요'), findsOneWidget);
    await tapText(tester, '그대로 두기');
    expect(app.api.of(_save), isEmpty);

    await tapText(tester, '수정하기');
    await tapText(tester, '수정하기');
    expect(app.api.of(_save).single.body, {
      'version': 3,
      'placeName': '새빛체육관',
      'feeWon': null,
      'description': null,
    });
    expect(find.text('모집 글을 수정했어요'), findsOneWidget);
    expect(find.text('모임 관리'), findsOneWidget);

    // 다시 열면 고치던 내용이 아니라 지금 글이 나온다.
    app.api.handlers[_detail] = FakeApi.reply(
      200,
      _mine({'version': 4, 'placeName': '서버체육관'}),
    );
    await _edit(tester);
    expect(find.text('서버체육관'), findsOneWidget);
  });

  testWidgets('급수 구간은 번호를 붙여 모두 보내고, 승인한 수보다 줄일 수 없다', (tester) async {
    final app = await _open(tester);
    await _edit(tester);
    await tapText(tester, '다음');
    final less = find.byTooltip('1번째 구간 인원 줄이기');
    await tester.ensureVisible(less);
    for (var i = 0; i < 4; i++) {
      await tester.tap(less, warnIfMissed: false);
      await tester.pumpAndSettle();
    }
    await tapText(tester, '다음');
    // 인원만 바뀌면 묻지 않는다.
    await tapText(tester, '수정하기');
    expect(app.api.of(_save).single.body, {
      'version': 3,
      'slots': [
        {
          'slotId': 41,
          'minSkillLevel': 'C',
          'maxSkillLevel': 'B',
          'capacity': 2,
        },
        {
          'slotId': 42,
          'minSkillLevel': 'BEGINNER',
          'maxSkillLevel': 'D',
          'capacity': 2,
        },
      ],
    });
  });

  testWidgets('막힌 이유는 그 항목이 있는 단계에 나오고 고친 내용이 남는다', (tester) async {
    for (final (code, heading) in [
      ('SLOT_IN_USE', '어떤 급수가\n몇 명 필요한가요?'),
      ('SLOT_RANGE_EXCLUDES_MEMBERS', '어떤 급수가\n몇 명 필요한가요?'),
      ('SLOT_CAPACITY_BELOW_TAKEN', '어떤 급수가\n몇 명 필요한가요?'),
      ('GENDER_CONDITION_EXCLUDES_MEMBERS', '마지막으로 확인해요'),
      ('MEETUP_DUPLICATED', '언제, 어디서 치나요?'),
    ]) {
      await _open(
        tester,
        handlers: {_save: FakeApi.error(409, code, '서버가 준 이유')},
      );
      await _edit(tester);
      await _toLast(tester);
      await _enter(tester, 1, '주차할 수 있어요');
      await tapText(tester, '수정하기');
      expect(find.text(heading), findsOneWidget, reason: code);
      expect(
        find.text(
          code == 'MEETUP_DUPLICATED'
              ? '같은 시각, 같은 장소에 연 모임이 이미 있어요'
              : '서버가 준 이유',
        ),
        findsOneWidget,
        reason: code,
      );
      while (find.text('다음').evaluate().isNotEmpty) {
        await tapText(tester, '다음');
      }
      expect(find.text('주차할 수 있어요'), findsOneWidget);
    }
  });

  testWidgets('연결이 끊겨도 내용이 남고 다시 누르면 모든 항목을 보낸다', (tester) async {
    final app = await _open(tester, handlers: {_save: FakeApi.offline()});
    await _edit(tester);
    await _toLast(tester);
    await _enter(tester, 1, '주차할 수 있어요');
    await tapText(tester, '수정하기');
    expect(find.text('인터넷 연결을 확인하고 다시 시도해 주세요'), findsOneWidget);
    app.api.handlers[_save] = FakeApi.reply(200, _mine());
    await tapText(tester, '수정하기');
    final sent = app.api.of(_save).map((request) => request.body).toList();
    expect(sent.first, {'version': 3, 'description': '주차할 수 있어요'});
    expect(sent.last, {
      'version': 3,
      'type': 'PERSONAL',
      'startAt': '2026-12-31T05:00:00Z',
      'endAt': '2026-12-31T08:00:00Z',
      'areaCode': '11380',
      'placeName': '한빛체육관',
      'slots': hasLength(2),
      'reservedMembers': hasLength(1),
      'genderCondition': isNotNull,
      'matchTypes': isA<List<Object?>>(),
      'feeWon': 8000,
      'description': '주차할 수 있어요',
    });
    expect(find.text('모집 글을 수정했어요'), findsOneWidget);
  });

  testWidgets('답을 놓친 뒤 원래대로 되돌려도 보내서 지금 글을 알려 준다', (tester) async {
    final app = await _open(tester, handlers: {_save: FakeApi.offline()});
    await _edit(tester);
    await _toLast(tester);
    await _enter(tester, 1, '주차할 수 있어요');
    await tapText(tester, '수정하기');
    await _enter(tester, 1, '실내화만 챙겨 오세요');
    app.api.handlers[_save] = FakeApi.reply(409, {
      'code': 'MEETUP_VERSION_MISMATCH',
      'message': '그사이 바뀌었어요',
      'meetup': _mine({'version': 4, 'description': '주차할 수 있어요'}),
    });
    await tapText(tester, '수정하기');
    expect(find.text('바꾼 내용이 없어요'), findsNothing);
    await tapText(tester, '확인했어요');
    await _toLast(tester);
    expect(find.text('주차할 수 있어요'), findsOneWidget);
    // 다시 채운 뒤에는 바꾼 것이 없으면 보내지 않는다.
    await tapText(tester, '수정하기');
    expect(find.text('바꾼 내용이 없어요'), findsOneWidget);
    expect(app.api.of(_save), hasLength(2));
  });

  testWidgets('답을 놓친 뒤 장소만 되돌려도 모두 보내고, 바꾸지 않은 장소로 묻지 않는다', (tester) async {
    final app = await _open(tester, handlers: {_save: FakeApi.offline()});
    await _edit(tester);
    await _enter(tester, 0, '새빛체육관');
    await _toLast(tester);
    await _enter(tester, 1, '주차할 수 있어요');
    await tapText(tester, '수정하기');
    expect(find.text('장소를 바꿀까요?'), findsOneWidget);
    await tapText(tester, '수정하기');
    for (var i = 0; i < 2; i++) {
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
    }
    await _enter(tester, 0, '한빛체육관');
    await _toLast(tester);
    await tapText(tester, '수정하기');
    expect(find.textContaining('바꿀까요?'), findsNothing);
    expect(app.api.of(_save), hasLength(2));
    expect(
      app.api.of(_save).last.body,
      allOf(
        containsPair('placeName', '한빛체육관'),
        containsPair('description', '주차할 수 있어요'),
      ),
    );
  });

  testWidgets('답을 놓친 뒤 나가면 모임 관리를 새로 읽는다', (tester) async {
    final app = await _open(tester, handlers: {_save: FakeApi.offline()});
    await _edit(tester);
    await _enter(tester, 0, '새빛체육관');
    await _toLast(tester);
    await tapText(tester, '수정하기');
    await tapText(tester, '수정하기');
    app.api.handlers[_detail] = FakeApi.reply(
      200,
      _mine({'version': 4, 'placeName': '새빛체육관'}),
    );
    for (var i = 0; i < 3; i++) {
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
    }
    await tapText(tester, '나가기');
    expect(find.text('은평구 새빛체육관'), findsOneWidget);
  });

  testWidgets('다른 기기에서 먼저 고쳤으면 응답에 온 글로 다시 채운다', (tester) async {
    final app = await _open(
      tester,
      handlers: {
        _save: FakeApi.reply(409, {
          'code': 'MEETUP_VERSION_MISMATCH',
          'message': '그사이 바뀌었어요',
          'meetup': _mine({'version': 4, 'placeName': '서버체육관'}),
        }),
      },
    );
    await _edit(tester);
    await _toLast(tester);
    await _enter(tester, 1, '주차할 수 있어요');
    await tapText(tester, '수정하기');
    expect(find.text('그사이 글이 바뀌었어요'), findsOneWidget);
    await tapText(tester, '확인했어요');
    expect(find.text('서버체육관'), findsOneWidget);

    app.api.handlers[_save] = FakeApi.reply(200, _mine());
    await _toLast(tester);
    expect(find.text('주차할 수 있어요'), findsNothing);
    await _enter(tester, 1, '새 한마디');
    await tapText(tester, '수정하기');
    expect(app.api.of(_save).last.body, {'version': 4, 'description': '새 한마디'});
  });

  testWidgets('그사이 시작했으면 알리고 모임 관리로 돌아간다', (tester) async {
    await _open(
      tester,
      handlers: {
        _save: FakeApi.error(409, 'MEETUP_ALREADY_STARTED', '이미 시작한 모임이에요'),
      },
    );
    await _edit(tester);
    await _toLast(tester);
    await _enter(tester, 1, '주차할 수 있어요');
    await tapText(tester, '수정하기');
    expect(find.text('수정하지 못했어요'), findsOneWidget);
    await tapText(tester, '확인했어요');
    expect(find.text('모임 관리'), findsOneWidget);
  });

  testWidgets('바꾼 것이 있으면 나가기 전에 확인하고, 나가면 지운다', (tester) async {
    await _open(tester);
    await _edit(tester);
    await _enter(tester, 0, '새빛체육관');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('수정을 그만둘까요?'), findsOneWidget);
    await tapText(tester, '나가기');
    expect(find.text('모임 관리'), findsOneWidget);
    await _edit(tester);
    expect(find.text('한빛체육관'), findsOneWidget);
    expect(find.text('새빛체육관'), findsNothing);
  });

  testWidgets('로그인이 풀렸다가 돌아온 회원에게만 고치던 내용이 남는다', (tester) async {
    for (final (memberId, kept) in [(1, true), (2, false)]) {
      final app = await _open(tester);
      await _edit(tester);
      await _enter(tester, 0, '새빛체육관');
      await app.container.read(sessionProvider.notifier).clear();
      await tester.pumpAndSettle();
      expect(find.text('새빛체육관'), findsNothing);

      app.api.handlers['GET /api/v1/members/me'] = FakeApi.reply(
        200,
        profileJson({'memberId': memberId}),
      );
      await app.container
          .read(sessionProvider.notifier)
          .save(memberCredentials);
      await tester.pumpAndSettle();
      expect(
        find.text('새빛체육관'),
        kept ? findsOneWidget : findsNothing,
        reason: '$memberId',
      );
    }
  });

  testWidgets('마감한 글은 안내하고, 취소하거나 시작한 글은 고칠 수 없다', (tester) async {
    await _open(tester, detail: {'status': 'CLOSED'});
    await _edit(tester);
    expect(find.text('모집을 마감한 글이에요. 고쳐도 다시 모집하지는 않아요'), findsOneWidget);

    for (final (changes, reason) in [
      ({'status': 'CANCELED'}, '취소한 모임은 수정할 수 없어요'),
      ({'startAt': '2026-12-30T02:00:00Z'}, '시작한 모임은 수정할 수 없어요'),
      (
        {
          'pendingApplicationCount': null,
          'myEligibility': {'applicable': true, 'reason': null},
        },
        '내가 연 모임만 수정할 수 있어요',
      ),
    ]) {
      final app = await _open(tester, detail: changes);
      if (!reason.startsWith('내가')) expect(find.text('모집 글 수정'), findsNothing);
      app.container.read(routerProvider).go(AppRoutes.edit(1));
      await tester.pumpAndSettle();
      expect(find.text(reason), findsOneWidget);
    }
  });

  testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _open(tester);
    await _edit(tester);
    await _toLast(tester);
    expect(tester.takeException(), isNull);
  });
}
