import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/app/router.dart';
import 'package:minton_match/app/routes.dart';
import 'package:minton_match/components/app_button.dart';

import '../../support/fake_api.dart';
import '../../support/pump.dart';

const _detail = 'GET /api/v1/meetups/1';
const _applicants = 'GET /api/v1/meetups/1/applications';
const _participants = 'GET /api/v1/meetups/1/participants';
const _approve = 'POST /api/v1/applications/7/approve';
const _reject = 'POST /api/v1/applications/7/reject';
const _close = 'POST /api/v1/meetups/1/close';
const _cancel = 'POST /api/v1/meetups/1/cancel';

class _Server {
  Map<String, dynamic> detail = {
    'slots': [slotJson('C', 'B', 4, seatsLeft: 2, forMe: false)],
    'myEligibility': {'applicable': false, 'reason': 'HOST'},
    'pendingApplicationCount': 1,
  };
  List<Object> applicants = [applicantJson()];
  List<Object> participants = [participantJson('도윤')];
  late TestApp app;

  Future<void> open(
    WidgetTester tester, {
    Map<String, Handler> handlers = const {},
    String? route,
    DateTime Function()? clock,
  }) async {
    app = await pumpApp(
      tester,
      credentials: memberCredentials,
      clock: clock,
      handlers: {
        _detail: (_) async => (200, detailJson(detail)),
        _applicants: (_) async => (200, applicants),
        _participants: (_) async => (200, participants),
        ...handlers,
      },
    );
    app.container.read(routerProvider).go(route ?? AppRoutes.manage(1));
    await tester.pumpAndSettle();
    // 아래에 깔린 상세는 화면을 그리지 않아 응답을 따로 기다려야 한다.
    await tester.pump(const Duration(milliseconds: 1));
    await tester.pumpAndSettle();
  }
}

bool _enabled(WidgetTester tester, String label) =>
    tester.widget<AppButton>(find.widgetWithText(AppButton, label)).onPressed !=
    null;

void main() {
  testWidgets('신청, 참가자, 취소한 사람을 나눠 보여준다', (tester) async {
    final server = _Server()
      ..applicants = [
        applicantJson(),
        applicantJson(
          {'applicationId': 8, 'nickname': '새내기'},
          {'participationCount': 0, 'firstTime': true},
        ),
      ]
      ..participants = [
        participantJson('도윤'),
        participantJson('서연', status: 'CANCELED', late: true),
        participantJson('현우', status: 'CANCELED'),
      ];
    await server.open(tester);
    for (final text in [
      'B~C 2/4명',
      '확인할 신청 2건',
      '참여 4회 · 노쇼 1회',
      '첫 참여',
      '참가자 1명',
      '취소한 사람 2명',
      '늦은 취소',
    ]) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    expect(server.app.api.of(_participants).single.options.queryParameters, {
      'includeCanceled': true,
    });
    expect(
      tester.getTopLeft(find.text('유나')).dy,
      lessThan(tester.getTopLeft(find.text('새내기')).dy),
    );
  });

  testWidgets('신청이 없는 것과 불러오지 못한 것을 구분한다', (tester) async {
    final server = _Server()
      ..applicants = []
      ..participants = [];
    await server.open(tester);
    expect(find.text('아직 확인할 신청이 없어요'), findsOneWidget);
    expect(find.textContaining('취소한 사람'), findsNothing);

    final failing = _Server();
    await failing.open(tester, handlers: {_applicants: FakeApi.offline()});
    expect(find.text('인터넷 연결을 확인하고 다시 시도해 주세요'), findsOneWidget);
    expect(find.text('아직 확인할 신청이 없어요'), findsNothing);
    failing.app.api.handlers[_applicants] = FakeApi.reply(200, <Object>[]);
    await tapText(tester, '다시 불러오기');
    expect(find.text('아직 확인할 신청이 없어요'), findsOneWidget);
  });

  testWidgets('주최자가 아니면 열 수 없다', (tester) async {
    await _Server().open(
      tester,
      handlers: {_applicants: FakeApi.error(403, 'NOT_HOST', '내가 연 모임이 아니에요')},
    );
    expect(find.text('내가 연 모임이 아니에요'), findsOneWidget);
    expect(find.text('모임 취소하기'), findsNothing);
  });

  testWidgets('상세와 모임 관리를 오가도 화면이 쌓이지 않는다', (tester) async {
    await _Server().open(tester, route: AppRoutes.meetup(1));
    await tapText(tester, '모임 관리');
    await tapText(tester, '모집 글 보기');
    expect(find.text('실내화만 챙겨 오세요'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('모임 찾기'), findsOneWidget);
  });

  testWidgets('신청자 정보에 판단할 내용이 모두 보인다', (tester) async {
    final server = _Server()
      ..applicants = [
        applicantJson({
          'appliedSkillLevel': 'D',
          'skillLevelUpdatedAt': '2026-12-19T15:30:00Z',
          'careerMonths': 18,
          'introduction': '주말에 쳐요',
        }),
      ];
    await server.open(tester);
    await tapText(tester, '유나');
    for (final text in [
      'C (자가 신고) · 여성',
      '신청할 때 D · 지금 C',
      '급수를 2026년 12월 20일에 바꿨어요',
      '4',
      '1',
      '2',
      '은평구에 살아서 가까워요',
      '구력',
      '1년 6개월',
      '주말에 쳐요',
      '2026년 12월에 가입했어요',
      '2자리',
    ]) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    expect(find.text('레슨 기간'), findsNothing);
    expect(find.text('첫 참여'), findsNothing);
  });

  testWidgets('급수를 바꾸지 않았고 선택 정보가 없으면 적지 않는다', (tester) async {
    await _Server().open(tester, route: AppRoutes.applicant(1, 7));
    expect(find.textContaining('신청할 때'), findsNothing);
    expect(find.textContaining('바꿨어요'), findsNothing);
    expect(find.text('구력'), findsNothing);
    expect(find.text('소개'), findsNothing);
  });

  testWidgets('승인하면 참가자로 옮겨진다', (tester) async {
    final server = _Server();
    final gate = Completer<void>();
    await server.open(
      tester,
      handlers: {
        _approve: (_) async {
          await gate.future;
          server
            ..applicants = []
            ..participants = [participantJson('도윤'), participantJson('유나')];
          return (200, applicantJson({'status': 'APPROVED'}));
        },
      },
    );
    await tapText(tester, '유나');
    await tester.tap(find.text('승인'));
    await tester.pump();
    // 처리 중에는 어느 쪽도 다시 누를 수 없다.
    expect(_enabled(tester, '거절'), isFalse);
    gate.complete();
    await tester.pumpAndSettle();
    expect(server.app.api.of(_approve), hasLength(1));
    expect(find.text('유나 님을 승인했어요'), findsOneWidget);
    expect(find.text('참가자 2명'), findsOneWidget);
    expect(find.text('아직 확인할 신청이 없어요'), findsOneWidget);
  });

  testWidgets('거절은 먼저 확인한다', (tester) async {
    final server = _Server();
    await server.open(
      tester,
      handlers: {
        _reject: (_) async {
          server.applicants = [];
          return (200, applicantJson({'status': 'REJECTED'}));
        },
      },
    );
    await tapText(tester, '유나');
    await tapText(tester, '거절');
    expect(find.text('이 신청을 거절할까요?'), findsOneWidget);
    await tapText(tester, '그대로 두기');
    expect(server.app.api.of(_reject), isEmpty);
    await tapText(tester, '거절');
    await tapText(tester, '거절하기');
    expect(find.text('신청을 거절했어요'), findsOneWidget);
    expect(find.text('확인할 신청 0건'), findsOneWidget);
  });

  testWidgets('자리가 찼으면 승인은 막고 거절은 할 수 있다', (tester) async {
    final server = _Server()
      // 신청에 딸려 오는 구간의 남은 자리는 믿지 않고 상세의 것을 쓴다.
      ..applicants = [
        applicantJson({'slot': slotJson('C', 'B', 4)}),
      ]
      ..detail = {
        'slots': [slotJson('C', 'B', 4, seatsLeft: 0, forMe: false)],
        'pendingApplicationCount': 1,
      };
    await server.open(tester, route: AppRoutes.applicant(1, 7));
    expect(find.text('B~C 자리가 모두 찼어요. 자리가 나면 승인할 수 있어요'), findsOneWidget);
    expect(_enabled(tester, '승인'), isFalse);
    expect(_enabled(tester, '거절'), isTrue);
  });

  testWidgets('그사이 취소된 신청이면 알리고 목록을 새로 읽는다', (tester) async {
    final server = _Server();
    await server.open(
      tester,
      handlers: {
        _approve: (request) {
          server.applicants = [];
          return FakeApi.error(409, 'APPLICATION_NOT_PENDING', '이미 처리한 신청이에요')(
            request,
          );
        },
      },
    );
    await tapText(tester, '유나');
    await tapText(tester, '승인');
    expect(find.text('승인하지 못했어요'), findsOneWidget);
    // 답을 놓친 적이 없으면 승인됐는지 따로 묻지 않는다.
    expect(
      server.app.api
          .of(_applicants)
          .where(
            (request) => request.options.queryParameters['status'] != null,
          ),
      isEmpty,
    );
    await tapText(tester, '확인했어요');
    expect(find.text('모임 관리'), findsOneWidget);
    expect(find.text('아직 확인할 신청이 없어요'), findsOneWidget);
    expect(find.text('유나 님을 승인했어요'), findsNothing);
  });

  group('승인의 답을 받지 못한 뒤 다시 누르면', () {
    const offline = '인터넷 연결을 확인하고 다시 시도해 주세요';

    /// 첫 승인은 답이 끊기고, 다음부터는 이미 처리한 신청이라고 답한다.
    Future<_Server> lose(
      WidgetTester tester, {
      required Handler approved,
    }) async {
      final server = _Server();
      var tries = 0;
      await server.open(
        tester,
        handlers: {
          _applicants: (request) async =>
              request.options.queryParameters['status'] == 'APPROVED'
              ? await approved(request)
              : (200, server.applicants),
          _approve: (request) {
            server.applicants = [];
            return tries++ == 0
                ? FakeApi.offline()(request)
                : FakeApi.error(409, 'APPLICATION_NOT_PENDING', '이미 처리한 신청이에요')(
                    request,
                  );
          },
        },
      );
      await tapText(tester, '유나');
      await tapText(tester, '승인');
      expect(find.text(offline), findsOneWidget);
      await tapText(tester, '승인');
      return server;
    }

    testWidgets('승인돼 있으면 성공으로 보여준다', (tester) async {
      await lose(
        tester,
        approved: FakeApi.reply(200, [
          applicantJson({'applicationId': 3, 'status': 'APPROVED'}),
          applicantJson({'status': 'APPROVED'}),
        ]),
      );
      expect(find.text('승인하지 못했어요'), findsNothing);
      expect(find.text('유나 님을 승인했어요'), findsOneWidget);
      expect(find.text('모임 관리'), findsOneWidget);
      expect(find.text('아직 확인할 신청이 없어요'), findsOneWidget);
    });

    testWidgets('신청자가 취소했으면 이유를 알린다', (tester) async {
      // 닉네임이 같아도 다른 신청이면 승인된 것이 아니다.
      await lose(
        tester,
        approved: FakeApi.reply(200, [
          applicantJson({'applicationId': 3, 'status': 'APPROVED'}),
        ]),
      );
      expect(find.text('승인하지 못했어요'), findsOneWidget);
      expect(find.text('이미 처리한 신청이에요'), findsOneWidget);
      await tapText(tester, '확인했어요');
      expect(find.text('유나 님을 승인했어요'), findsNothing);
      expect(find.text('모임 관리'), findsOneWidget);
    });

    testWidgets('확인하지 못하면 다시 누를 수 있다', (tester) async {
      var checks = 0;
      final server = await lose(
        tester,
        approved: (request) => checks++ == 0
            ? FakeApi.offline()(request)
            : FakeApi.reply(200, [
                applicantJson({'status': 'APPROVED'}),
              ])(request),
      );
      expect(find.text(offline), findsOneWidget);
      expect(find.text('승인하지 못했어요'), findsNothing);
      expect(find.text('유나 님을 승인했어요'), findsNothing);
      expect(_enabled(tester, '승인'), isTrue);
      await tapText(tester, '승인');
      expect(find.text('유나 님을 승인했어요'), findsOneWidget);
      expect(server.app.api.of(_approve), hasLength(3));
    });
  });

  testWidgets('서버가 바빠 처리하지 못했으면 그 자리에서 다시 누른다', (tester) async {
    final server = _Server();
    await server.open(
      tester,
      handlers: {
        _approve: FakeApi.error(503, 'SERVICE_BUSY', '잠시 후 다시 시도해 주세요'),
      },
    );
    await tapText(tester, '유나');
    await tester.tap(find.text('승인'));
    await tester.pump(const Duration(milliseconds: 400));
    await tester.pump(const Duration(seconds: 2));
    await tester.pumpAndSettle();
    expect(find.text('잠시 후 다시 시도해 주세요'), findsOneWidget);
    expect(_enabled(tester, '승인'), isTrue);
  });

  testWidgets('마감하면 마감 버튼만 사라지고 신청은 남는다', (tester) async {
    final server = _Server();
    await server.open(
      tester,
      handlers: {
        _close: (_) async {
          server.detail = {...server.detail, 'status': 'CLOSED'};
          return (200, detailJson(server.detail));
        },
      },
    );
    await tapText(tester, '모집 마감하기');
    expect(find.textContaining('다시 모집할 수 없어요'), findsOneWidget);
    await tapText(tester, '마감하기');
    expect(find.text('모집을 마감했어요'), findsOneWidget);
    expect(find.text('모집 마감하기'), findsNothing);
    expect(find.text('모임 취소하기'), findsOneWidget);
    await tapText(tester, '유나');
    expect(_enabled(tester, '승인'), isTrue);
  });

  for (final (applicants, participants, message) in [
    (
      1,
      1,
      '되돌릴 수 없어요. 기다리는 신청 1건과 참가자 1명도 함께 취소되고, '
          '상대의 내 모임에 취소된 모임으로 표시돼요',
    ),
    (
      0,
      1,
      '되돌릴 수 없어요. 참가자 1명도 함께 취소되고, '
          '상대의 내 모임에 취소된 모임으로 표시돼요',
    ),
    (0, 0, '되돌릴 수 없어요'),
  ]) {
    testWidgets('모임 취소의 확인 문구: $applicants, $participants', (tester) async {
      final server = _Server();
      if (applicants == 0) server.applicants = [];
      if (participants == 0) server.participants = [];
      await server.open(tester);
      await tapText(tester, '모임 취소하기');
      expect(find.text(message), findsOneWidget);
    });
  }

  testWidgets('모임을 취소하면 되돌릴 버튼이 없다', (tester) async {
    final server = _Server();
    await server.open(
      tester,
      handlers: {
        _cancel: (_) async {
          server
            ..detail = {...server.detail, 'status': 'CANCELED'}
            ..applicants = []
            ..participants = [
              participantJson('도윤', status: 'CANCELED_BY_HOST'),
            ];
          return (200, <String, Object>{});
        },
      },
    );
    await tapText(tester, '모임 취소하기');
    await tapText(tester, '모임 취소하기');
    expect(find.text('모임을 취소했어요'), findsOneWidget);
    expect(find.text('취소된 모임이에요'), findsOneWidget);
    expect(find.text('모임 취소하기'), findsNothing);
    expect(find.text('모집 마감하기'), findsNothing);
  });

  testWidgets('시작한 모임은 마감하거나 취소할 수 없다', (tester) async {
    await _Server().open(tester, clock: () => DateTime.utc(2026, 12, 31, 5));
    expect(find.text('모집 마감하기'), findsNothing);
    expect(find.text('모임 취소하기'), findsNothing);
  });

  testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _Server().open(tester);
    expect(tester.takeException(), isNull);
    await tapText(tester, '유나');
    expect(tester.takeException(), isNull);
  });
}
