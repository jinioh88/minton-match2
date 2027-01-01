import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/components/app_button.dart';
import 'package:minton_match/core/auth/tokens.dart';
import 'package:minton_match/features/auth/kakao_login_button.dart';
import 'package:minton_match/features/meetup/meetup_filter.dart';

import '../../support/fake_api.dart';
import '../../support/pump.dart';

const _detail = 'GET /api/v1/meetups/1';
const _apply = 'POST /api/v1/meetups/1/applications';
const _withdraw = 'DELETE /api/v1/meetups/1/applications/me';
const _leave = 'DELETE /api/v1/meetups/1/participants/me';
const _eligible = {
  'myEligibility': {'applicable': true, 'reason': null},
};

Map<String, dynamic> _open([Map<String, dynamic> changes = const {}]) => {
  ..._eligible,
  'forMe': true,
  'slots': [
    slotJson('C', 'B', 4, forMe: true),
    slotJson('BEGINNER', 'D', 2, forMe: false),
  ],
  ...changes,
};

Map<String, dynamic> _with({
  String? application,
  String? participation,
  String lateFrom = '2026-12-30T05:00:00Z',
  Map<String, dynamic> changes = const {},
}) => _open({
  'myEligibility': {'applicable': false, 'reason': 'ALREADY_APPLIED'},
  if (application != null) 'myApplication': applicationJson(application),
  if (participation != null)
    'myParticipation': participationJson(participation, lateFrom: lateFrom),
  ...changes,
});

/// 서버의 상세를 [state]로 바꿔 가며 연다.
class _Server {
  _Server(this.state);

  Map<String, dynamic> state;
  late TestApp app;

  Future<void> open(
    WidgetTester tester, {
    Map<String, Handler> handlers = const {},
    Credentials? credentials = memberCredentials,
    DateTime Function()? clock,
  }) async {
    app = await pumpApp(
      tester,
      credentials: credentials,
      clock: clock,
      handlers: {_detail: (_) async => (200, detailJson(state)), ...handlers},
    );
    app.container.read(routerProvider).go(AppRoutes.meetup(1));
    await tester.pumpAndSettle();
  }

  Handler then(Map<String, dynamic> next, int status, [Object? body]) =>
      (_) async {
        state = next;
        return (status, body);
      };
}

bool _enabled(WidgetTester tester, String label) =>
    tester.widget<AppButton>(find.widgetWithText(AppButton, label)).onPressed !=
    null;

void main() {
  group('신청하기', () {
    testWidgets('한마디를 적어 보내면 상세에 승인 대기로 나온다', (tester) async {
      final server = _Server(_open());
      await server.open(
        tester,
        handlers: {
          _apply: (request) => server.then(
            _with(application: 'PENDING'),
            201,
            applicationJson('PENDING'),
          )(request),
        },
      );
      await tapText(tester, '신청하기');
      expect(find.text('B~C 자리에 신청해요'), findsOneWidget);
      expect(find.text('승인된 뒤 취소하면 늦은 취소로 기록돼요'), findsNothing);
      await tester.enterText(find.byType(EditableText), '  잘 부탁드려요  ');
      await tapText(tester, '신청 보내기');

      expect(server.app.api.of(_apply).single.body, {'message': '잘 부탁드려요'});
      expect(find.text('신청을 보냈어요'), findsOneWidget);
      expect(find.text('승인을 기다리고 있어요'), findsOneWidget);
      expect(find.text('신청 취소'), findsOneWidget);
    });

    testWidgets('한마디를 비워도 보낸다', (tester) async {
      final server = _Server(_open());
      await server.open(tester, handlers: {_apply: FakeApi.reply(201, {})});
      await tapText(tester, '신청하기');
      await tapText(tester, '신청 보내기');
      expect(server.app.api.of(_apply).single.body, {'message': null});
    });

    for (final (kind, text) in [
      ('APPLIED', '같은 시간에 신청한 모임이 있어요'),
      ('GOING', '같은 시간에 가기로 한 모임이 있어요'),
    ]) {
      testWidgets('겹치는 모임을 알리고 막지 않는다: $kind', (tester) async {
        final server = _Server(
          _open({
            'scheduleConflict': {'kind': kind, 'meetupId': 2},
          }),
        );
        await server.open(
          tester,
          handlers: {
            'GET /api/v1/meetups/2': FakeApi.reply(
              200,
              detailJson({'meetupId': 2, 'placeName': '다른체육관'}),
            ),
          },
        );
        await tapText(tester, '신청하기');
        expect(find.text(text), findsOneWidget);
        expect(_enabled(tester, '신청 보내기'), isTrue);
        await tapText(tester, '그 모임 보기');
        expect(find.text('은평구 다른체육관'), findsOneWidget);
        await tester.tap(find.byType(BackButton));
        await tester.pumpAndSettle();
        expect(find.text('신청 보내기'), findsOneWidget);
      });
    }

    testWidgets('시작이 24시간 안이면 늦은 취소를 미리 알린다', (tester) async {
      final server = _Server(_open());
      await server.open(tester, clock: () => DateTime.utc(2026, 12, 30, 5, 1));
      await tapText(tester, '신청하기');
      expect(find.text('승인된 뒤 취소하면 늦은 취소로 기록돼요'), findsOneWidget);
    });

    testWidgets('연결이 끊겼다가 다시 눌러도 한 번 신청한 것으로 끝난다', (tester) async {
      final server = _Server(_open());
      await server.open(tester, handlers: {_apply: FakeApi.offline()});
      await tapText(tester, '신청하기');
      await tester.enterText(find.byType(EditableText), '안녕하세요');
      await tapText(tester, '신청 보내기');
      expect(find.text('인터넷 연결을 확인하고 다시 시도해 주세요'), findsOneWidget);
      expect(find.text('안녕하세요'), findsOneWidget);

      server.app.api.handlers[_apply] = (request) {
        server.state = _with(application: 'PENDING');
        return FakeApi.error(409, 'ALREADY_APPLIED', '이미 신청했어요')(request);
      };
      await tapText(tester, '신청 보내기');
      expect(find.text('신청을 보냈어요'), findsOneWidget);
      expect(find.text('승인을 기다리고 있어요'), findsOneWidget);
    });

    testWidgets('그사이 자리가 찼으면 이유를 알리고 상세를 새로 읽는다', (tester) async {
      final server = _Server(_open());
      await server.open(
        tester,
        handlers: {
          _apply: (request) {
            server.state = _open({
              'myEligibility': {'applicable': false, 'reason': 'SLOT_FULL'},
              'slots': [
                slotJson(
                  'C',
                  'B',
                  4,
                  seatsLeft: 0,
                  forMe: false,
                  inRange: true,
                ),
              ],
            });
            return FakeApi.error(409, 'SLOT_FULL', '자리가 모두 찼어요')(request);
          },
        },
      );
      await tapText(tester, '신청하기');
      await tapText(tester, '신청 보내기');
      expect(find.text('신청하지 못했어요'), findsOneWidget);
      await tapText(tester, '확인했어요');
      expect(find.text('B~C 자리가 모두 찼어요'), findsOneWidget);
      expect(_enabled(tester, 'B~C 자리가 모두 찼어요'), isFalse);
      expect(find.text('신청을 보냈어요'), findsNothing);
    });

    testWidgets('비회원은 로그인하고 보던 글로 돌아온다', (tester) async {
      final server = _Server({});
      await server.open(
        tester,
        credentials: null,
        handlers: {
          _detail: (request) async =>
              (200, detailJson(request.token == null ? {} : _open())),
          'POST /api/v1/auth/social-login': FakeApi.reply(
            200,
            loginJson('ACTIVE'),
          ),
        },
      );
      await tapText(tester, '신청하기');
      await tester.tap(find.byType(KakaoLoginButton));
      await tester.pumpAndSettle();
      expect(find.text('실내화만 챙겨 오세요'), findsOneWidget);
      await tapText(tester, '신청하기');
      expect(find.text('신청 보내기'), findsOneWidget);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      expect(find.text('모임 찾기'), findsOneWidget);
    });

    testWidgets('프로필을 끝내지 않았으면 프로필 입력으로 간다', (tester) async {
      final server = _Server({
        'myEligibility': {'applicable': false, 'reason': 'PROFILE_REQUIRED'},
      });
      await server.open(tester, credentials: profileRequiredCredentials);
      await tapText(tester, '신청하기');
      expect(find.text('어떻게 불러 드릴까요?'), findsOneWidget);
    });

    testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
      useSmallScreen(tester);
      final server = _Server(
        _open({
          'scheduleConflict': {'kind': 'GOING', 'meetupId': 2},
        }),
      );
      await server.open(tester);
      await tapText(tester, '신청하기');
      expect(tester.takeException(), isNull);
    });
  });

  group('내 상태', () {
    for (final (application, participation, title, button) in [
      ('PENDING', null, '승인을 기다리고 있어요', '신청 취소'),
      ('REJECTED', null, '이번에는 함께하지 못해요', '비슷한 모임 보기'),
      ('REJECTED', 'CANCELED', '이번에는 함께하지 못해요', '비슷한 모임 보기'),
      ('EXPIRED', null, '신청 기간이 지났어요', '다른 모임 보기'),
      ('APPROVED', 'JOINED', '참가가 확정됐어요', '참가 취소'),
    ]) {
      testWidgets('$application, $participation', (tester) async {
        await _Server(
          _with(application: application, participation: participation),
        ).open(tester);
        expect(find.text(title), findsOneWidget);
        expect(find.text(button), findsOneWidget);
        expect(find.text('신청하기'), findsNothing);
      });
    }

    for (final (application, participation, message) in [
      ('CANCELED_BY_HOST', null, findsNothing),
      ('APPROVED', 'CANCELED_BY_HOST', findsOneWidget),
    ]) {
      testWidgets('주최자가 취소함: $application', (tester) async {
        await _Server(
          _with(
            application: application,
            participation: participation,
            changes: {'status': 'CANCELED', 'composition': <Object>[]},
          ),
        ).open(tester);
        expect(find.text('주최자가 모임을 취소했어요'), findsOneWidget);
        expect(find.text('취소된 모임이에요'), findsNothing);
        expect(find.text('내 취소 기록에는 남지 않아요'), message);
        expect(find.text('다른 모임 보기'), findsOneWidget);
      });
    }

    for (final (application, participation) in [
      ('CANCELED', null),
      ('APPROVED', 'CANCELED'),
    ]) {
      testWidgets('내가 취소했으면 다시 신청할 수 있다: $application', (tester) async {
        await _Server(
          _with(
            application: application,
            participation: participation,
            changes: _eligible,
          ),
        ).open(tester);
        expect(_enabled(tester, '신청하기'), isTrue);
      });
    }

    testWidgets('시작한 모임은 취소할 수 없다', (tester) async {
      await _Server(
        _with(
          application: 'APPROVED',
          participation: 'JOINED',
          changes: {'status': 'CLOSED'},
        ),
      ).open(tester, clock: () => DateTime.utc(2026, 12, 31, 5));
      expect(find.text('모임이 진행 중이에요'), findsOneWidget);
      expect(find.text('시작한 모임은 취소할 수 없어요'), findsOneWidget);
      expect(find.byType(AppButton), findsNothing);
    });
  });

  group('비슷한 모임 보기', () {
    for (final (name, now, day) in [
      ('날짜와 동네를 고른다', testNow, DateTime.utc(2026, 12, 31)),
      ('지난 날짜는 빼고 동네만 고른다', DateTime.utc(2027, 1, 1), null),
    ]) {
      testWidgets(name, (tester) async {
        final server = _Server(_with(application: 'REJECTED'));
        await server.open(tester, clock: () => now);
        await tapText(tester, '비슷한 모임 보기');
        expect(find.text('모임 찾기'), findsOneWidget);
        final filter = server.app.container.read(chosenFilterProvider);
        expect(filter.areaCodes, {'11380'});
        expect(filter.day, day);
      });
    }
  });

  group('신청 취소', () {
    testWidgets('확인을 받고 취소하면 다시 신청할 수 있다', (tester) async {
      final server = _Server(_with(application: 'PENDING'));
      await server.open(
        tester,
        handlers: {
          _withdraw: (request) => server.then(
            _open({'myApplication': applicationJson('CANCELED')}),
            204,
          )(request),
        },
      );
      await tapText(tester, '신청 취소');
      expect(find.text('자리가 남아 있으면 다시 신청할 수 있어요'), findsOneWidget);
      await tapText(tester, '그대로 두기');
      expect(server.app.api.of(_withdraw), isEmpty);
      await tapText(tester, '신청 취소');
      await tapText(tester, '신청 취소하기');
      expect(find.text('신청을 취소했어요'), findsOneWidget);
      expect(_enabled(tester, '신청하기'), isTrue);
    });

    testWidgets('마감됐으면 다시 신청할 수 없다고 알린다', (tester) async {
      await _Server(
        _with(application: 'PENDING', changes: {'status': 'CLOSED'}),
      ).open(tester);
      await tapText(tester, '신청 취소');
      expect(find.text('모집이 마감돼 다시 신청할 수 없어요'), findsOneWidget);
    });

    testWidgets('그사이 승인됐으면 알리고 참가로 바뀐다', (tester) async {
      final server = _Server(_with(application: 'PENDING'));
      await server.open(
        tester,
        handlers: {
          _withdraw: (request) {
            server.state = _with(
              application: 'APPROVED',
              participation: 'JOINED',
            );
            return FakeApi.error(409, 'ALREADY_APPROVED', '이미 승인됐어요')(request);
          },
        },
      );
      await tapText(tester, '신청 취소');
      await tapText(tester, '신청 취소하기');
      expect(find.text('이미 승인됐어요'), findsOneWidget);
      await tapText(tester, '확인했어요');
      expect(find.text('참가가 확정됐어요'), findsOneWidget);
    });
  });

  group('참가 취소', () {
    testWidgets('24시간보다 전이면 늦은 취소가 아니라고 알린다', (tester) async {
      final server = _Server(
        _with(application: 'APPROVED', participation: 'JOINED'),
      );
      await server.open(
        tester,
        handlers: {
          _leave: (request) => server.then(_open(), 200, {
            'participantId': 9,
            'status': 'CANCELED',
            'lateCancellation': false,
          })(request),
        },
      );
      await tapText(tester, '참가 취소');
      expect(
        find.text('지금 취소하면 늦은 취소로 기록되지 않아요. 자리는 다른 사람에게 열려요'),
        findsOneWidget,
      );
      await tapText(tester, '참가 취소하기');
      expect(find.text('참가를 취소했어요'), findsOneWidget);
      expect(_enabled(tester, '신청하기'), isTrue);
    });

    testWidgets('24시간 안이고 마감됐으면 둘 다 알린다', (tester) async {
      await _Server(
        _with(
          application: 'APPROVED',
          participation: 'JOINED',
          lateFrom: '2026-12-30T03:00:00Z',
          changes: {'status': 'CLOSED'},
        ),
      ).open(tester);
      await tapText(tester, '참가 취소');
      expect(
        find.text('시작까지 24시간이 남지 않아 늦은 취소로 기록돼요. 모집이 마감돼 다시 신청할 수 없어요'),
        findsOneWidget,
      );
    });

    testWidgets('확인하는 사이 24시간 전이 지났으면 응답대로 알린다', (tester) async {
      await _Server(_with(application: 'APPROVED', participation: 'JOINED'))
          .open(
            tester,
            handlers: {
              _leave: FakeApi.reply(200, {'lateCancellation': true}),
            },
          );
      await tapText(tester, '참가 취소');
      await tapText(tester, '참가 취소하기');
      expect(find.text('참가를 취소했어요. 늦은 취소로 기록됐어요'), findsOneWidget);
    });
  });
}
