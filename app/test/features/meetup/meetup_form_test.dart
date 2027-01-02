import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/components/app_button.dart';
import 'package:minton_match/components/app_pick_field.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/auth/tokens.dart';
import 'package:minton_match/core/push/push_service.dart';
import 'package:minton_match/features/auth/kakao_login_button.dart';

import '../../support/fake_api.dart';
import '../../support/fake_push.dart';
import '../../support/pump.dart';

const _create = 'POST /api/v1/meetups';
const _list = 'GET /api/v1/meetups';
const _login = 'POST /api/v1/auth/social-login';

final _created = FakeApi.reply(201, detailJson({'meetupId': 7}));
final _detail = {
  'GET /api/v1/meetups/7': FakeApi.reply(
    200,
    detailJson({
      'meetupId': 7,
      'host': {'nickname': '셔틀콕', 'skillLevel': 'C', 'isMe': true},
      'myEligibility': {'applicable': false, 'reason': 'HOST'},
    }),
  ),
};

Handler _conflict(String code, String message, [int? id]) =>
    FakeApi.reply(409, {'code': code, 'message': message, 'meetupId': ?id});

Future<TestApp> _open(
  WidgetTester tester, {
  Map<String, Handler> handlers = const {},
  PushService push = const NoPush(),
}) async {
  final app = await pumpApp(
    tester,
    push: push,
    credentials: memberCredentials,
    handlers: {..._detail, ...handlers},
  );
  await tester.tap(_openButton);
  await tester.pumpAndSettle();
  return app;
}

final _openButton = find.descendant(
  of: find.byType(AppBar),
  matching: find.text('모임 열기'),
);

Future<void> _enter(WidgetTester tester, int index, String text) async {
  final field = find.byType(EditableText).at(index);
  await tester.ensureVisible(field);
  await tester.enterText(field, text);
  await tester.pumpAndSettle();
}

/// 이름표가 [label]인 칸을 눌러 [option]을 고른다.
Future<void> _pick(WidgetTester tester, String label, String option) async {
  await tapText(tester, label);
  await tapText(tester, option);
}

Future<void> _schedule(WidgetTester tester) async {
  await _pick(tester, '날짜를 골라 주세요', '31');
  await tester.tap(find.text('고르기').first);
  await tester.pumpAndSettle();
  await tapText(tester, '14:00');
  await _enter(tester, 0, '한빛체육관');
  await tapText(tester, '다음');
}

/// 마지막 구간의 급수를 고른다.
Future<void> _slot(WidgetTester tester, String high, String low) async {
  for (final (label, grade) in [('높은 급수', high), ('낮은 급수', low)]) {
    final field = find.descendant(
      of: find.widgetWithText(AppPickField, label).last,
      matching: find.byType(InkWell),
    );
    await tester.ensureVisible(field);
    await tester.pumpAndSettle();
    await tester.tap(field);
    await tester.pumpAndSettle();
    await tapText(tester, grade);
  }
}

Future<void> _toLast(WidgetTester tester) async {
  await _schedule(tester);
  await _slot(tester, 'B', 'C');
  await tapText(tester, '다음');
}

void main() {
  testWidgets('처음 모임을 연 뒤 알림을 안내하고, 닫으면 연 글이 나온다', (tester) async {
    await _open(tester, push: FakePush(), handlers: {_create: _created});
    await _toLast(tester);
    await tapText(tester, '모집 시작하기');
    expect(find.text('신청이 오면 알려 드릴까요?'), findsOneWidget);
    await tapText(tester, '나중에');
    expect(find.text('모집 글'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('모임 찾기'), findsOneWidget);
  });

  testWidgets('세 단계를 적으면 모임이 올라가고 상세가 열린다', (tester) async {
    final app = await _open(tester, handlers: {_create: _created});
    expect(find.text('은평구'), findsOneWidget); // 선호 동네의 첫 번째
    await _schedule(tester);

    await _slot(tester, 'B', 'C');
    for (final name in ['1번째 구간 인원 늘리기', 'A 급수 늘리기']) {
      await tester.ensureVisible(find.byTooltip(name));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip(name));
      await tester.pumpAndSettle();
    }
    await tapText(tester, '다음');

    expect(find.text('목 12/31 14:00~17:00'), findsOneWidget);
    expect(find.text('B~C 2자리'), findsOneWidget);
    expect(find.text('개인 · 참가비 미입력'), findsOneWidget);
    // 설명을 적은 뒤에도 안내가 남는다.
    await _enter(tester, 1, '반가워요');
    expect(find.text('누구나 볼 수 있고 검색에도 나와요. 연락처는 적지 마세요'), findsOneWidget);
    await _enter(tester, 0, '8000');
    expect(find.text('개인 · 8,000원'), findsOneWidget);
    await tapText(tester, '무료');
    expect(find.text('개인 · 무료'), findsOneWidget);
    await tapText(tester, '여성만');
    await tapText(tester, '혼복');
    final before = app.api.of(_list).length;
    await tapText(tester, '모집 시작하기');

    expect(app.api.of(_create).single.body, {
      'type': 'PERSONAL',
      'startAt': '2026-12-31T05:00:00Z',
      'endAt': '2026-12-31T08:00:00Z',
      'areaCode': '11380',
      'placeName': '한빛체육관',
      'slots': [
        {'minSkillLevel': 'C', 'maxSkillLevel': 'B', 'capacity': 2},
      ],
      'reservedMembers': [
        {'skillLevel': 'A', 'count': 1},
      ],
      'genderCondition': 'FEMALE_ONLY',
      'matchTypes': ['MIXED_DOUBLES'],
      'feeWon': 0,
      'description': '반가워요',
    });
    expect(find.text('모임을 열었어요'), findsOneWidget);
    expect(find.text('모임 관리'), findsOneWidget);

    // 뒤로 가면 새로 불러온 찾기가 나오고, 다시 열면 비어 있다.
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('모임 찾기'), findsOneWidget);
    expect(app.api.of(_list).length, before + 1);
    await tapText(tester, '모임 열기');
    expect(find.text('날짜를 골라 주세요'), findsOneWidget);
  });

  testWidgets('빠진 항목의 이유를 보여주고 넘어가지 않는다', (tester) async {
    await _open(tester);
    await tapText(tester, '다음');
    expect(find.text('날짜를 골라 주세요'), findsNWidgets(2));
    expect(find.text('체육관 이름을 2~30자로 적어 주세요'), findsOneWidget);
    expect(find.text('언제, 어디서 치나요?'), findsOneWidget);
  });

  testWidgets('종료는 시작을 먼저 골라야 한다', (tester) async {
    await _open(tester);
    await tapText(tester, '고르기');
    expect(find.text('시작 시각을 먼저 골라 주세요'), findsOneWidget);
  });

  testWidgets('급수가 겹치면 바로 알리고 넘어가지 않는다', (tester) async {
    await _open(tester);
    await _schedule(tester);
    await tapText(tester, '다음');
    expect(find.text('모집할 급수를 골라 주세요'), findsOneWidget);

    await _slot(tester, 'B', 'C');
    await tapText(tester, '급수 구간 추가');
    await _slot(tester, 'B', 'B');
    expect(find.textContaining('B 급수가 두 구간에'), findsOneWidget);
    await tapText(tester, '다음');
    expect(find.text('마지막으로 확인해요'), findsNothing);
    await tapText(tester, '삭제');
    await tapText(tester, '다음');
    expect(find.text('마지막으로 확인해요'), findsOneWidget);
  });

  testWidgets('구간은 여섯 개까지 더할 수 있다', (tester) async {
    await _open(tester);
    await _schedule(tester);
    for (var i = 0; i < 5; i++) {
      await tapText(tester, '급수 구간 추가');
    }
    expect(find.text('급수 구간 추가'), findsNothing);
    expect(find.text('삭제'), findsNWidgets(6));
  });

  testWidgets('참가비가 10만 원을 넘으면 보내지 않는다', (tester) async {
    final app = await _open(tester);
    await _toLast(tester);
    await _enter(tester, 0, '100001');
    await tapText(tester, '모집 시작하기');
    expect(find.text('참가비는 10만 원까지 적을 수 있어요'), findsNWidgets(2));
    expect(app.api.of(_create), isEmpty);
  });

  testWidgets('서버가 거절한 항목이 있는 단계로 돌아가고 적은 내용은 남는다', (tester) async {
    final app = await _open(
      tester,
      handlers: {
        _create: FakeApi.error(400, 'SLOT_RANGE_OVERLAPPED', '급수 구간이 서로 겹쳐요', {
          'slots': '초심~D와 D~C가 겹쳐요',
        }),
      },
    );
    await _toLast(tester);
    await tapText(tester, '모집 시작하기');
    expect(find.text('초심~D와 D~C가 겹쳐요'), findsOneWidget);
    expect(find.text('어떤 급수가\n몇 명 필요한가요?'), findsOneWidget);

    app.api.handlers[_create] = FakeApi.error(
      400,
      'MEETUP_DATE_OUT_OF_RANGE',
      '오늘부터 60일 뒤까지 고를 수 있어요',
    );
    await tapText(tester, '다음');
    await tapText(tester, '모집 시작하기');
    expect(find.text('오늘부터 60일 뒤까지 고를 수 있어요'), findsOneWidget);
    expect(find.text('한빛체육관'), findsOneWidget);
    expect(find.text('12월 31일 (목)'), findsOneWidget);
  });

  testWidgets('모집 중인 글이 너무 많으면 이유를 보여준다', (tester) async {
    await _open(
      tester,
      handlers: {
        _create: _conflict('MEETUP_LIMIT_EXCEEDED', '모집 중인 글이 너무 많아요'),
      },
    );
    await _toLast(tester);
    await tapText(tester, '모집 시작하기');
    expect(find.text('모집 중인 글이 너무 많아요'), findsOneWidget);
    expect(find.text('마지막으로 확인해요'), findsOneWidget);
  });

  testWidgets('답을 놓친 뒤 다시 누르면 올라가 있던 글을 연다', (tester) async {
    final app = await _open(tester, handlers: {_create: FakeApi.offline()});
    await _toLast(tester);
    await tapText(tester, '모집 시작하기');
    expect(find.textContaining('인터넷'), findsOneWidget);

    app.api.handlers[_create] = _conflict('MEETUP_DUPLICATED', '이미 있어요', 7);
    await tapText(tester, '모집 시작하기');
    expect(find.text('모임을 열었어요'), findsOneWidget);
    expect(find.text('모임 관리'), findsOneWidget);
  });

  testWidgets('같은 시각과 장소의 다른 글이 있으면 확인받고 연다', (tester) async {
    final app = await _open(tester, handlers: {_create: FakeApi.offline()});
    await _toLast(tester);
    await tapText(tester, '모집 시작하기');
    // 답을 놓친 뒤에 내용을 고치면 고친 내용은 올라가 있지 않다.
    await tapText(tester, '무료');
    app.api.handlers[_create] = _conflict('MEETUP_DUPLICATED', '이미 있어요', 7);
    await tapText(tester, '모집 시작하기');
    expect(find.text('이미 연 모임이 있어요'), findsOneWidget);
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    expect(find.text('마지막으로 확인해요'), findsOneWidget);

    await tapText(tester, '모집 시작하기');
    await tapText(tester, '모임 보기');
    expect(find.text('모임 관리'), findsOneWidget);
    expect(find.text('모임을 열었어요'), findsNothing);
  });

  testWidgets('뒤로 가면 앞 단계로, 처음이면 확인하고 나간다', (tester) async {
    await _open(tester);
    await _schedule(tester);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('언제, 어디서 치나요?'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tapText(tester, '그대로 두기');
    expect(find.text('한빛체육관'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tapText(tester, '나가기');
    expect(find.text('모임 찾기'), findsOneWidget);
  });

  testWidgets('비회원은 로그인하면 모임 열기로 오고, 뒤로 가면 찾기다', (tester) async {
    await pumpApp(
      tester,
      handlers: {_login: FakeApi.reply(200, loginJson('ACTIVE'))},
    );
    await tester.tap(_openButton);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(BackButton)); // 가입을 그만둔다
    await tester.pumpAndSettle();
    expect(find.text('모임 찾기'), findsOneWidget);

    await tester.tap(_openButton);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(KakaoLoginButton));
    await tester.pumpAndSettle();
    expect(find.text('언제, 어디서 치나요?'), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('모임 찾기'), findsOneWidget);
  });

  testWidgets('새로 가입해도 모임 열기로 온다', (tester) async {
    await pumpApp(
      tester,
      credentials: profileRequiredCredentials,
      handlers: {
        'GET /api/v1/members/nickname-availability': FakeApi.reply(200, {
          'available': true,
          'reason': null,
        }),
        'POST /api/v1/members/me/profile': FakeApi.reply(200, {
          'profile': profileJson(),
          'accessToken': 'access-9',
          'accessTokenExpiresIn': 1800,
        }),
      },
    );
    await tester.tap(find.byType(BackButton)); // 이어서 하던 프로필 입력을 나간다
    await tester.pumpAndSettle();
    await tester.tap(_openButton);
    await tester.pumpAndSettle();
    await enter(tester, '닉네임', '셔틀콕');
    await tapText(tester, '여성');
    await tapText(tester, '다음');
    await tapText(tester, 'C 설명');
    await tapText(tester, '다음');
    await tapText(tester, '은평구');
    await tapText(tester, '가입 마치기');
    expect(find.text('언제, 어디서 치나요?'), findsOneWidget);
  });

  testWidgets('적던 중에 로그인이 풀려도 다시 로그인하면 내용이 남아 있다', (tester) async {
    final app = await _open(
      tester,
      handlers: {
        _create: FakeApi.error(401, 'UNAUTHORIZED', '로그인이 필요해요'),
        'POST /api/v1/auth/token': FakeApi.error(
          401,
          'REFRESH_TOKEN_INVALID',
          '다시 로그인해 주세요',
        ),
        _login: FakeApi.reply(200, loginJson('ACTIVE', suffix: '2')),
      },
    );
    await _toLast(tester);
    await _enter(tester, 0, '8000');
    await tapText(tester, '모집 시작하기');
    expect(app.container.read(sessionStatusProvider), SessionStatus.guest);

    await tapText(tester, '가입하고 시작하기');
    await tester.tap(find.byType(KakaoLoginButton));
    await tester.pumpAndSettle();
    expect(app.storage.value?.status, MemberStatus.active);
    expect(find.text('마지막으로 확인해요'), findsOneWidget);
    expect(find.text('개인 · 8,000원'), findsOneWidget);
  });

  testWidgets('작은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _open(tester);
    await _toLast(tester);
    expect(find.text('마지막으로 확인해요'), findsOneWidget);
    expect(
      tester.widget<AppButton>(find.byType(AppButton).last).onPressed,
      isNotNull,
    );
    expect(tester.takeException(), isNull);
  });
}
