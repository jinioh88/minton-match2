import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/features/auth/kakao_login_button.dart';

import '../support/fake_api.dart';
import '../support/pump.dart';

const _login = 'POST /api/v1/auth/social-login';
const _signup = 'POST /api/v1/auth/signup';
const _check = 'GET /api/v1/members/nickname-availability';
const _create = 'POST /api/v1/members/me/profile';

final _signupRequired = FakeApi.reply(200, {
  'result': 'SIGNUP_REQUIRED',
  'signupToken': 'signup-1',
  'signupTokenExpiresIn': 600,
});
final _available = FakeApi.reply(200, {'available': true, 'reason': null});
final _created = FakeApi.reply(200, {
  'profile': profileJson(),
  'accessToken': 'access-9',
  'accessTokenExpiresIn': 1800,
});

Future<void> _openLogin(WidgetTester tester) async {
  await tapText(tester, '내 정보');
  await tapText(tester, '가입하고 시작하기');
}

Future<void> _tapKakao(WidgetTester tester) async {
  await tester.tap(find.byType(KakaoLoginButton));
  await tester.pumpAndSettle();
}

Future<void> _fillProfile(WidgetTester tester) async {
  await enter(tester, '닉네임', '셔틀콕');
  await tapText(tester, '여성');
  await tapText(tester, '다음');
  await tapText(tester, 'S 설명');
  await tapText(tester, '다음');
  await tapText(tester, '은평구');
}

void main() {
  testWidgets('새 이용자가 가입을 마치면 시작한 화면으로 돌아온다', (tester) async {
    final app = await pumpApp(
      tester,
      handlers: {
        _login: _signupRequired,
        _signup: FakeApi.reply(201, loginJson('PROFILE_REQUIRED')),
        _check: _available,
        _create: _created,
      },
    );
    await _openLogin(tester);
    await _tapKakao(tester);
    expect(app.api.of(_login).single.body, {
      'provider': 'KAKAO',
      'providerAccessToken': 'kakao-token',
    });

    await tapText(tester, '이용약관에 동의해요');
    expect(find.text('모두 확인하면 다음으로 갈 수 있어요'), findsOneWidget);
    await tapText(tester, '만 14세 이상이에요');
    await tapText(tester, '다음');
    expect(app.api.of(_signup).single.body, {
      'signupToken': 'signup-1',
      'ageConfirmed': true,
      'agreedTerms': [
        {'type': 'TERMS_OF_SERVICE', 'version': '2026-12-01'},
      ],
    });

    await _fillProfile(tester);
    await tapText(tester, '가입 마치기');

    expect(app.api.of(_create).single.body, {
      'nickname': '셔틀콕',
      'gender': 'FEMALE',
      'skillLevel': 'S',
      'areaCodes': ['11380'],
    });
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
    expect(app.storage.value?.accessToken, 'access-9');
    expect(app.storage.value?.refreshToken, 'refresh-1');
    expect(find.text('프로필 더 채우기'), findsOneWidget);
  });

  testWidgets('가입한 회원은 바로 시작한 화면으로 돌아온다', (tester) async {
    await pumpApp(
      tester,
      handlers: {_login: FakeApi.reply(200, loginJson('ACTIVE'))},
    );
    await _openLogin(tester);
    await _tapKakao(tester);
    expect(find.text('프로필 더 채우기'), findsOneWidget);
  });

  testWidgets('카카오에서 취소하면 오류 없이 로그인 화면에 남는다', (tester) async {
    final app = await pumpApp(tester, kakao: FakeKakao(token: null));
    await _openLogin(tester);
    await _tapKakao(tester);
    expect(find.byType(KakaoLoginButton), findsOneWidget);
    expect(find.textContaining('마치지 못했어요'), findsNothing);
    expect(app.api.of(_login), isEmpty);
  });

  testWidgets('카카오 로그인이 실패하면 이유를 보여주고 다시 할 수 있다', (tester) async {
    final kakao = FakeKakao(error: StateError('실패'));
    await pumpApp(
      tester,
      kakao: kakao,
      handlers: {_login: FakeApi.reply(200, loginJson('ACTIVE'))},
    );
    await _openLogin(tester);
    await _tapKakao(tester);
    expect(find.textContaining('마치지 못했어요'), findsOneWidget);
    kakao.error = null;
    await _tapKakao(tester);
    expect(find.text('프로필 더 채우기'), findsOneWidget);
  });

  testWidgets('가입 시간이 지나면 알리고 로그인으로 돌아간다', (tester) async {
    await pumpApp(
      tester,
      handlers: {
        _login: _signupRequired,
        _signup: FakeApi.error(401, 'SIGNUP_TOKEN_INVALID', '가입 시간이 지났어요'),
      },
    );
    await _openLogin(tester);
    await _tapKakao(tester);
    await tapText(tester, '모두 확인했어요');
    await tapText(tester, '다음');
    expect(find.text('가입 시간이 지났어요'), findsOneWidget);
    await tapText(tester, '로그인으로 돌아가기');
    expect(find.byType(KakaoLoginButton), findsOneWidget);
  });

  testWidgets('개인정보 처리방침은 체크 항목이 아니라 링크다', (tester) async {
    await pumpApp(tester, handlers: {_login: _signupRequired});
    await _openLogin(tester);
    await _tapKakao(tester);
    // 모두 확인, 만 14세, 이용약관
    expect(find.byType(Checkbox), findsNWidgets(3));
    await tapText(tester, '개인정보 처리방침 보기');
    expect(find.text('문서를 준비 중이에요'), findsOneWidget);
  });

  testWidgets('프로필 입력을 마치지 않았으면 거기서 이어서 한다', (tester) async {
    await pumpApp(tester, credentials: profileRequiredCredentials);
    expect(find.text('어떻게 불러 드릴까요?'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tapText(tester, '채팅');
    expect(find.text('이어서 입력하기'), findsOneWidget);
  });

  testWidgets('필수 항목이 없으면 이유를 보여주고 넘어가지 않는다', (tester) async {
    await pumpApp(
      tester,
      credentials: profileRequiredCredentials,
      handlers: {_check: _available},
    );
    await tapText(tester, '다음');
    expect(find.text('닉네임을 적어 주세요'), findsOneWidget);
    expect(find.text('성별을 골라 주세요'), findsOneWidget);
    await enter(tester, '닉네임', '셔틀콕');
    await tapText(tester, '여성');
    await tapText(tester, '다음');
    await tapText(tester, '다음');
    expect(find.text('급수를 골라 주세요'), findsNWidgets(2));
    await tapText(tester, 'C 설명');
    await tapText(tester, '다음');
    await tapText(tester, '가입 마치기');
    expect(find.text('동네를 한 곳 이상 골라 주세요'), findsOneWidget);
  });

  testWidgets('닉네임은 입력을 멈춘 뒤 한 번만 확인한다', (tester) async {
    final app = await pumpApp(
      tester,
      credentials: profileRequiredCredentials,
      handlers: {
        _check: FakeApi.reply(200, {
          'available': false,
          'reason': 'DUPLICATED',
        }),
      },
    );
    for (final text in ['셔틀', '셔틀콕', '셔틀콕왕']) {
      await tester.enterText(field('닉네임'), text);
      await tester.pump(const Duration(milliseconds: 100));
    }
    await tester.pump(const Duration(milliseconds: 500));
    await tester.pumpAndSettle();
    expect(app.api.of(_check).single.options.queryParameters, {
      'nickname': '셔틀콕왕',
    });
    expect(find.text('이미 쓰는 닉네임이에요'), findsOneWidget);
  });

  testWidgets('저장할 때 닉네임을 빼앗기면 첫 단계로 돌아가고 입력은 남는다', (tester) async {
    var calls = 0;
    final app = await pumpApp(
      tester,
      credentials: profileRequiredCredentials,
      handlers: {
        _check: _available,
        _create: (request) => ++calls == 1
            ? FakeApi.error(409, 'NICKNAME_DUPLICATED', '이미 쓰는 닉네임이에요')(request)
            : _created(request),
      },
    );
    await _fillProfile(tester);
    await tapText(tester, '가입 마치기');
    expect(find.text('어떻게 불러 드릴까요?'), findsOneWidget);
    expect(find.text('이미 쓰는 닉네임이에요'), findsOneWidget);

    await enter(tester, '닉네임', '콕셔틀');
    await tapText(tester, '다음');
    await tapText(tester, '다음');
    await tapText(tester, '가입 마치기');
    expect(app.api.of(_create).last.body, {
      'nickname': '콕셔틀',
      'gender': 'FEMALE',
      'skillLevel': 'S',
      'areaCodes': ['11380'],
    });
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
  });

  testWidgets('이미 마친 프로필이면 토큰을 새로 받고 회원이 된다', (tester) async {
    final app = await pumpApp(
      tester,
      credentials: profileRequiredCredentials,
      handlers: {
        _check: _available,
        _create: FakeApi.error(409, 'PROFILE_ALREADY_COMPLETED', '이미 마쳤어요'),
        'POST /api/v1/auth/token': FakeApi.reply(200, {
          'accessToken': 'access-2',
          'refreshToken': 'refresh-2',
        }),
      },
    );
    await _fillProfile(tester);
    await tapText(tester, '가입 마치기');
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
    expect(app.storage.value?.accessToken, 'access-2');
  });

  testWidgets('동네는 세 곳까지만 고른다', (tester) async {
    final app = await pumpApp(
      tester,
      credentials: profileRequiredCredentials,
      handlers: {_check: _available, _create: _created},
    );
    await _fillProfile(tester);
    for (final area in ['마포구', '서대문구', '덕양구']) {
      await tapText(tester, area);
    }
    expect(find.textContaining('모두 골랐어요'), findsOneWidget);
    await tapText(tester, '가입 마치기');
    expect(app.api.of(_create).single.body['areaCodes'], [
      '11380',
      '11440',
      '11410',
    ]);
  });

  testWidgets('작은 화면에서 글자를 키워도 가입을 마칠 수 있다', (tester) async {
    useSmallScreen(tester);
    final app = await pumpApp(
      tester,
      handlers: {
        _login: _signupRequired,
        _signup: FakeApi.reply(201, loginJson('PROFILE_REQUIRED')),
        _check: _available,
        _create: _created,
      },
    );
    await _openLogin(tester);
    await _tapKakao(tester);
    await tapText(tester, '모두 확인했어요');
    await tapText(tester, '다음');
    await _fillProfile(tester);
    await tapText(tester, '가입 마치기');
    expect(tester.takeException(), isNull);
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
  });
}
