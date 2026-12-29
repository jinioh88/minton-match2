import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/features/auth/kakao_login_button.dart';
import 'package:minton_match/features/auth/social_login.dart';
import 'package:minton_match/main.dart' as app;

/// 가짜 카카오 서버(`tool/fake_kakao.dart`)가 아는 토큰을 준다.
class _FakeKakao implements SocialLogin {
  _FakeKakao(this.token);

  final String token;

  @override
  Future<String?> signIn() async => token;

  @override
  Future<void> signOut() async {}
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();
  // 다른 것에 가려진 버튼을 누르면 실패하게 한다.
  WidgetController.hitTestWarningShouldBeFatal = true;

  // 돌릴 때마다 새 회원으로 가입한다.
  final id = DateTime.now().millisecondsSinceEpoch;
  final nickname = '통합${id % 100000000}';
  final kakao = _FakeKakao('fake-$id');

  Future<void> start(WidgetTester tester) async {
    await tester.pumpWidget(const SizedBox());
    await app.startApp(
      overrides: [kakaoLoginProvider.overrideWithValue(kakao)],
    );
    await tester.pumpAndSettle();
  }

  /// 서버 응답을 기다린다.
  Future<void> waitFor(WidgetTester tester, Finder finder) async {
    final deadline = DateTime.now().add(const Duration(seconds: 15));
    while (finder.evaluate().isEmpty) {
      if (DateTime.now().isAfter(deadline)) {
        final texts = find
            .byType(Text)
            .evaluate()
            .map((element) => (element.widget as Text).data);
        fail(
          '나타나지 않음: ${finder.describeMatch(Plurality.one)}\n'
          '화면의 글자: ${texts.join(' | ')}',
        );
      }
      await tester.pump(const Duration(milliseconds: 100));
    }
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, String text) async {
    final finder = find.text(text);
    await waitFor(tester, finder);
    await tester.ensureVisible(finder.last);
    await tester.pumpAndSettle();
    await tester.tap(finder.last);
    await tester.pumpAndSettle();
  }

  Future<void> login(WidgetTester tester) async {
    await tap(tester, '내 정보');
    await tap(tester, '가입하고 시작하기');
    await tester.tap(find.byType(KakaoLoginButton));
  }

  testWidgets('가입하고 프로필을 고치고 로그아웃한 뒤 다시 로그인한다', (tester) async {
    await start(tester);
    expect(find.text('모임 찾기'), findsOneWidget);

    await login(tester);
    await tap(tester, '모두 확인했어요');
    await tap(tester, '다음');

    // 프로필 입력 중에 앱을 다시 켜면 이어서 한다.
    await waitFor(tester, find.text('어떻게 불러 드릴까요?'));
    await start(tester);
    await waitFor(tester, find.text('어떻게 불러 드릴까요?'));

    await tester.enterText(find.byType(EditableText).first, nickname);
    await waitFor(tester, find.text('쓸 수 있는 닉네임이에요'));
    await tap(tester, '여성');
    await tap(tester, '다음');
    await tap(tester, 'S');
    await tap(tester, '다음');
    await tap(tester, '은평구');
    await tap(tester, '가입 마치기');

    await tap(tester, '내 정보');
    await waitFor(tester, find.text(nickname));
    expect(find.text('S (자가 신고)'), findsOneWidget);

    // 선택 정보에 동의하고 구력을 1년 6개월로 적는다.
    await tap(tester, '프로필 더 채우기');
    await waitFor(tester, find.text('저장하기'));
    final fields = find.byType(EditableText);
    await tester.ensureVisible(fields.at(1));
    await tester.enterText(fields.at(1), '1');
    await tester.enterText(fields.at(2), '6');
    await tap(tester, '선택 정보를 저장하는 데 동의해요');
    await tap(tester, '저장하기');
    await waitFor(tester, find.text('1년 6개월'));

    // 쓰던 동네를 그대로 두고 하나를 더한다.
    await tap(tester, '프로필 더 채우기');
    await tap(tester, '은평구');
    await waitFor(tester, find.text('고르기'));
    await tap(tester, '마포구');
    await tap(tester, '고르기');
    await tap(tester, '저장하기');
    await waitFor(tester, find.text('은평구, 마포구'));

    // 이미 동의했으므로 다시 묻지 않는다.
    await tap(tester, '프로필 더 채우기');
    await waitFor(tester, find.text('저장하기'));
    expect(find.byType(Checkbox), findsNothing);
    await tester.ensureVisible(find.byType(EditableText).last);
    await tester.enterText(find.byType(EditableText).last, '반가워요');
    await tap(tester, '저장하기');
    await waitFor(tester, find.text('반가워요'));

    // 선택 항목을 비우면 지워진다.
    await tap(tester, '프로필 더 채우기');
    await waitFor(tester, find.text('저장하기'));
    await tester.ensureVisible(find.byType(EditableText).last);
    await tester.enterText(find.byType(EditableText).last, '');
    await tap(tester, '저장하기');
    await waitFor(tester, find.text('로그아웃'));
    expect(find.text('반가워요'), findsNothing);
    expect(find.text('1년 6개월'), findsOneWidget);

    // 앱을 다시 켜도 로그인되어 있다.
    await start(tester);
    await tap(tester, '내 정보');
    await waitFor(tester, find.text(nickname));

    await tap(tester, '로그아웃');
    await tap(tester, '로그아웃하기');
    await waitFor(tester, find.text('가입하고 시작하기'));

    // 다시 로그인하면 같은 회원이다.
    await login(tester);
    await waitFor(tester, find.text(nickname));
    expect(find.text('1년 6개월'), findsOneWidget);
  });
}
