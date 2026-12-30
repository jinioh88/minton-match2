import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/core/auth/session.dart';

import '../support/fake_api.dart';
import '../support/pump.dart';

const _patch = 'PATCH /api/v1/members/me/profile';
const _logout = 'POST /api/v1/auth/logout';

Future<TestApp> _openMe(
  WidgetTester tester, {
  Map<String, Handler> handlers = const {},
  Map<String, dynamic> profile = const {},
  Map<String, Object> preferences = const {},
}) async {
  final app = await pumpApp(
    tester,
    credentials: memberCredentials,
    preferences: preferences,
    handlers: {
      'GET /api/v1/members/me': FakeApi.reply(200, profileJson(profile)),
      ...handlers,
    },
  );
  await tapText(tester, '내 정보');
  return app;
}

final _saved = FakeApi.reply(200, profileJson({'nickname': '바뀐이름'}));

void main() {
  testWidgets('내 정보에 프로필이 보인다', (tester) async {
    await _openMe(tester, profile: {'careerMonths': 18, 'lessonMonths': 0});
    for (final text in [
      '셔틀콕',
      'C (자가 신고)',
      '여성',
      '은평구, 고양시 덕양구',
      '1년 6개월',
      '받은 적 없음',
      '2027년 1월', // 한국 시간
      '프로필 더 채우기',
    ]) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
  });

  testWidgets('불러오지 못하면 다시 불러올 수 있다', (tester) async {
    var calls = 0;
    await _openMe(
      tester,
      handlers: {
        'GET /api/v1/members/me': (request) => ++calls == 1
            ? FakeApi.offline()(request)
            : FakeApi.reply(200, profileJson())(request),
      },
    );
    expect(find.text('셔틀콕'), findsNothing);
    await tapText(tester, '다시 불러오기');
    expect(find.text('셔틀콕'), findsOneWidget);
  });

  testWidgets('로그아웃하면 비회원이 되고 마지막 로그인 수단은 남는다', (tester) async {
    final app = await _openMe(
      tester,
      preferences: {'lastLoginProvider': 'KAKAO'},
      handlers: {_logout: FakeApi.reply(204)},
    );
    await tapText(tester, '로그아웃');
    expect(find.text('다른 기기에서도 30분 안에 로그아웃돼요.'), findsOneWidget);
    await tapText(tester, '그대로 두기');
    expect(app.api.of(_logout), isEmpty);

    await tapText(tester, '로그아웃');
    await tapText(tester, '로그아웃하기');
    expect(app.storage.value, isNull);
    expect(app.kakao.signOuts, 1);
    await tapText(tester, '가입하고 시작하기');
    expect(find.text('마지막에 카카오로 로그인했어요'), findsOneWidget);
  });

  testWidgets('연결이 끊겨 로그아웃하지 못하면 이유를 알리고 로그인을 유지한다', (tester) async {
    final app = await _openMe(tester, handlers: {_logout: FakeApi.offline()});
    await tapText(tester, '로그아웃');
    await tapText(tester, '로그아웃하기');
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
    expect(find.textContaining('인터넷'), findsOneWidget);
  });

  testWidgets('바꾼 항목만 보내고 내 정보에 반영한다', (tester) async {
    final app = await _openMe(tester, handlers: {_patch: _saved});
    await tapText(tester, '프로필 더 채우기');
    expect(find.text('바뀐 내용이 없어요'), findsOneWidget);

    await tapText(tester, '남성');
    await tapText(tester, '저장하기');
    expect(app.api.of(_patch).single.body, {'gender': 'MALE'});
    expect(find.text('프로필을 저장했어요'), findsOneWidget);
    expect(find.text('바뀐이름'), findsOneWidget);
  });

  testWidgets('선택 정보는 동의해야 저장된다', (tester) async {
    final app = await _openMe(tester, handlers: {_patch: _saved});
    await tapText(tester, '프로필 더 채우기');
    await enter(tester, '구력 (년)', '1');
    await enter(tester, '구력 (개월)', '6');
    await tapText(tester, '저장하기');
    expect(find.text('선택 정보를 저장하려면 동의해 주세요'), findsOneWidget);
    expect(app.api.of(_patch), isEmpty);

    await tapText(tester, '선택 정보를 저장하는 데 동의해요');
    await tapText(tester, '저장하기');
    expect(app.api.of(_patch).single.body, {
      'careerMonths': 18,
      'optionalInfoConsent': {'version': '2026-12-01'},
    });
  });

  testWidgets('동의한 기록이 있으면 다시 묻지 않는다', (tester) async {
    final app = await _openMe(
      tester,
      profile: {
        'optionalInfoConsent': {
          'version': '2026-12-01',
          'agreedAt': '2026-12-29T01:00:00Z',
        },
      },
      handlers: {_patch: _saved},
    );
    await tapText(tester, '프로필 더 채우기');
    expect(find.byType(Checkbox), findsNothing);
    expect(find.textContaining('탈퇴할 때까지 보관'), findsOneWidget);
    await enter(tester, '소개', '반가워요');
    await tapText(tester, '저장하기');
    expect(app.api.of(_patch).single.body, {'introduction': '반가워요'});
  });

  testWidgets('값이 있어도 동의 기록이 없으면 고칠 때 동의를 받는다', (tester) async {
    final app = await _openMe(
      tester,
      profile: {'introduction': '반가워요'},
      handlers: {_patch: _saved},
    );
    await tapText(tester, '프로필 더 채우기');
    await enter(tester, '소개', '안녕하세요');
    await tapText(tester, '저장하기');
    expect(find.text('선택 정보를 저장하려면 동의해 주세요'), findsOneWidget);
    expect(app.api.of(_patch), isEmpty);
  });

  testWidgets('선택 정보를 비우면 지운다', (tester) async {
    final app = await _openMe(
      tester,
      profile: {'careerMonths': 18, 'lessonMonths': 3, 'introduction': '반가워요'},
      handlers: {_patch: _saved},
    );
    await tapText(tester, '프로필 수정');
    // 동의 기록이 없어도 지우는 것은 바로 된다.
    await enter(tester, '구력 (년)', '');
    await enter(tester, '구력 (개월)', '');
    await enter(tester, '소개', '');
    await tapText(tester, '저장하기');
    expect(app.api.of(_patch).single.body, {
      'careerMonths': null,
      'introduction': null,
    });
  });

  testWidgets('잘못된 기간은 저장하지 않는다', (tester) async {
    final app = await _openMe(tester, profile: {'careerMonths': 18});
    await tapText(tester, '프로필 더 채우기');
    await enter(tester, '구력 (개월)', '12');
    await tapText(tester, '저장하기');
    expect(find.text('구력과 레슨 기간을 확인해 주세요'), findsOneWidget);
    expect(app.api.of(_patch), isEmpty);
  });

  testWidgets('급수와 동네를 창에서 바꾼다', (tester) async {
    final app = await _openMe(tester, handlers: {_patch: _saved});
    await tapText(tester, '프로필 더 채우기');
    await tapText(tester, 'C');
    await tapText(tester, 'S 설명');
    await tapText(tester, '은평구, 고양시 덕양구');
    await tapText(tester, '은평구');
    await tapText(tester, '고르기');
    await tapText(tester, '저장하기');
    expect(app.api.of(_patch).single.body, {
      'skillLevel': 'S',
      'areaCodes': ['41281'],
    });
  });

  testWidgets('저장하지 않고 나가면 확인한다', (tester) async {
    await _openMe(tester);
    await tapText(tester, '프로필 더 채우기');
    await tapText(tester, '남성');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tapText(tester, '그대로 두기');
    expect(find.text('저장하기'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tapText(tester, '나가기');
    expect(find.text('저장하기'), findsNothing);
  });

  testWidgets('수정하다 로그인이 만료되면 가입 안내로 돌아간다', (tester) async {
    await _openMe(
      tester,
      handlers: {
        _patch: FakeApi.error(401, 'UNAUTHORIZED', '로그인이 필요해요'),
        'POST /api/v1/auth/token': FakeApi.error(
          401,
          'REFRESH_TOKEN_INVALID',
          '다시 로그인해 주세요',
        ),
      },
    );
    await tapText(tester, '프로필 더 채우기');
    await tapText(tester, '남성');
    await tapText(tester, '저장하기');
    expect(find.text('가입하고 시작하기'), findsOneWidget);
  });

  testWidgets('작은 화면에서 글자를 키워도 수정 화면이 넘치지 않는다', (tester) async {
    useSmallScreen(tester);
    await _openMe(tester);
    await tapText(tester, '프로필 더 채우기');
    await tapText(tester, 'C');
    expect(tester.takeException(), isNull);
  });
}
