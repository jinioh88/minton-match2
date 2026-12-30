import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/auth/tokens.dart';

import '../../support/fake_api.dart';
import '../../support/pump.dart';

const _route = 'GET /api/v1/meetups/1';
const _host = {'nickname': '재훈', 'skillLevel': 'C', 'isMe': false};

Future<TestApp> _open(
  WidgetTester tester,
  Handler handler, {
  Credentials? credentials = memberCredentials,
  Map<String, Handler> handlers = const {},
}) async {
  final app = await pumpApp(
    tester,
    credentials: credentials,
    handlers: {_route: handler, ...handlers},
  );
  app.container.read(routerProvider).go(AppRoutes.meetup(1));
  await tester.pumpAndSettle();
  return app;
}

Handler _reply(Map<String, dynamic> changes) =>
    FakeApi.reply(200, detailJson(changes));

Map<String, dynamic> _because(String? reason) => {
  'host': _host,
  'myEligibility': {'applicable': reason == null, 'reason': reason},
};

void main() {
  testWidgets('비회원에게 구성과 자리는 보이고 주최자는 보이지 않는다', (tester) async {
    await _open(tester, _reply({}), credentials: null);
    for (final text in [
      '목 12/31 14:00~17:00',
      '개인 · 8,000원 · 성별 무관',
      '지금 모인 사람 5명',
      'B 1명 · C 3명 · D 1명',
      '4자리',
      '2자리',
      '주최자의 한마디',
      '실내화만 챙겨 오세요',
      '신청은 준비 중이에요',
    ]) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    expect(find.text('내 급수'), findsNothing);
  });

  testWidgets('회원에게 내 자리와 주최자가 보인다', (tester) async {
    await _open(
      tester,
      _reply({
        ..._because(null),
        'forMe': true,
        'matchTypes': ['MIXED_DOUBLES', 'MENS_DOUBLES'],
        'slots': [
          slotJson('C', 'B', 4, forMe: true),
          slotJson('BEGINNER', 'D', 2, forMe: false),
        ],
      }),
    );
    expect(find.text('내 급수'), findsOneWidget);
    expect(find.text('주최자 재훈의 한마디'), findsOneWidget);
    expect(find.text('개인 · 8,000원 · 성별 무관 · 남복 · 혼복'), findsOneWidget);
    expect(find.text('신청은 준비 중이에요'), findsOneWidget);
  });

  final blocked = {
    'HOST': '내가 연 모임이에요',
    'NO_SLOT_FOR_MY_LEVEL': 'C 급수는 모집하지 않아요',
    'GENDER_NOT_MATCHED': '남성만 신청할 수 있어요',
    'SLOT_FULL': 'B~C 자리가 모두 찼어요',
    'NOT_OPEN': '모집이 끝났어요',
    'SOMETHING_NEW': '지금은 신청할 수 없어요',
  };
  for (final MapEntry(key: reason, value: label) in blocked.entries) {
    testWidgets('신청할 수 없는 이유: $reason', (tester) async {
      await _open(
        tester,
        _reply({
          ..._because(reason),
          'forMe': false,
          'genderCondition': 'MALE_ONLY',
          'slots': [
            slotJson(
              'C',
              'B',
              4,
              seatsLeft: reason == 'SLOT_FULL' ? 0 : 4,
              forMe: false,
              inRange: true,
            ),
          ],
        }),
      );
      expect(find.text(label), findsOneWidget);
      expect(
        find.text('자리가 찼어요'),
        reason == 'SLOT_FULL' ? findsOneWidget : findsNothing,
      );
      expect(
        find.text('성별 조건이 맞지 않아요'),
        reason == 'GENDER_NOT_MATCHED' ? findsOneWidget : findsNothing,
      );
    });
  }

  testWidgets('마감된 글은 비회원에게도 끝났다고 알린다', (tester) async {
    await _open(tester, _reply({'status': 'CLOSED'}), credentials: null);
    expect(find.text('모집이 끝났어요'), findsOneWidget);
  });

  testWidgets('취소된 글은 일시와 장소만 남긴다', (tester) async {
    await _open(
      tester,
      FakeApi.reply(
        200,
        detailJson({
          'status': 'CANCELED',
          'composition': <Object>[],
          'myEligibility': {'applicable': false, 'reason': 'NOT_OPEN'},
        })..remove('description'),
      ),
    );
    expect(find.text('취소된 모임이에요'), findsOneWidget);
    expect(find.text('은평구 한빛체육관'), findsOneWidget);
    expect(find.text('남은 자리'), findsNothing);
    expect(find.textContaining('한마디'), findsNothing);
    await tapText(tester, '다른 모임 보기');
    expect(find.text('모임 찾기'), findsOneWidget);
  });

  testWidgets('없는 글이면 알리고, 연결 오류면 다시 불러온다', (tester) async {
    final app = await _open(
      tester,
      FakeApi.error(404, 'MEETUP_NOT_FOUND', '없는 모임이에요'),
    );
    expect(find.text('모임을 찾을 수 없어요'), findsOneWidget);

    app.api.handlers['GET /api/v1/meetups/2'] = FakeApi.offline();
    app.container.read(routerProvider).go(AppRoutes.meetup(2));
    await tester.pumpAndSettle();
    app.api.handlers['GET /api/v1/meetups/2'] = _reply({});
    await tapText(tester, '다시 불러오기');
    expect(find.text('실내화만 챙겨 오세요'), findsOneWidget);
  });

  testWidgets('로그인 상태가 바뀌면 다시 불러온다', (tester) async {
    final app = await _open(
      tester,
      (request) => _reply(request.token == null ? {} : _because(null))(request),
    );
    expect(find.text('주최자 재훈의 한마디'), findsOneWidget);
    await app.container.read(sessionProvider.notifier).clear();
    await tester.pumpAndSettle();
    expect(find.text('주최자의 한마디'), findsOneWidget);
    await app.container.read(sessionProvider.notifier).save(memberCredentials);
    await tester.pumpAndSettle();
    expect(find.text('주최자 재훈의 한마디'), findsOneWidget);
  });

  testWidgets('로그인이 완전히 만료되면 오류 대신 비회원 화면이 나온다', (tester) async {
    final app = await _open(
      tester,
      (request) => request.token == null
          ? _reply({})(request)
          : FakeApi.error(401, 'UNAUTHORIZED', '로그인이 필요해요')(request),
      handlers: {
        'POST /api/v1/auth/token': FakeApi.error(
          401,
          'REFRESH_TOKEN_INVALID',
          '다시 로그인해 주세요',
        ),
      },
    );
    expect(app.container.read(sessionStatusProvider), SessionStatus.guest);
    expect(find.text('주최자의 한마디'), findsOneWidget);
  });

  testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _open(tester, _reply({..._because('SLOT_FULL'), 'forMe': false}));
    expect(tester.takeException(), isNull);
  });
}
