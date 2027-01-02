import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_match/components/app_pick_field.dart';
import 'package:minton_match/core/api/api_client.dart';
import 'package:minton_match/core/app_config.dart';
import 'package:minton_match/core/push/push_service.dart';
import 'package:minton_match/features/auth/kakao_login_button.dart';
import 'package:minton_match/features/auth/social_login.dart';
import 'package:minton_match/features/meetup/meetup_card.dart';
import 'package:minton_match/main.dart' as app;

/// 가짜 카카오 서버(`tool/fake_kakao.dart`)가 아는 토큰을 준다.
class _FakeKakao implements SocialLogin {
  _FakeKakao(this.token);

  /// 바꾸면 다른 카카오 계정으로 로그인한다.
  String token;

  @override
  Future<String?> signIn() async => token;

  @override
  Future<void> signOut() async {}
}

/// 켜 두면 글 수정이 서버에 닿은 뒤 답만 끊는다.
class _LostReply extends Interceptor {
  bool on = false;

  @override
  void onResponse(
    Response<dynamic> response,
    ResponseInterceptorHandler handler,
  ) {
    final options = response.requestOptions;
    if (on && options.method == 'PATCH') {
      handler.reject(
        DioException.connectionError(requestOptions: options, reason: '끊김'),
      );
    } else {
      handler.next(response);
    }
  }
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();
  // 다른 것에 가려진 버튼을 누르면 실패하게 한다.
  WidgetController.hitTestWarningShouldBeFatal = true;

  // 돌릴 때마다 새 회원으로 가입한다.
  final id = DateTime.now().millisecondsSinceEpoch;
  final nickname = '통합${id % 100000000}';
  final kakao = _FakeKakao('fake-$id');

  final lostReply = _LostReply();

  Future<void> start(WidgetTester tester) async {
    await tester.pumpWidget(const SizedBox());
    await app.startApp(
      // 권한 안내와 기기의 권한 창이 끼어들지 않게 한다. 실제 푸시는 따로 확인한다.
      push: const NoPush(),
      overrides: [
        kakaoLoginProvider.overrideWithValue(kakao),
        dioProvider.overrideWith(
          (ref) =>
              Dio(BaseOptions(baseUrl: AppConfig.apiBaseUrl))
                ..interceptors.add(lostReply),
        ),
      ],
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

  Future<void> back(WidgetTester tester) async {
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
  }

  /// 로그인 화면에서 새 회원으로 가입한다.
  Future<void> signUp(WidgetTester tester, String name, String grade) async {
    await tester.tap(find.byType(KakaoLoginButton));
    await tap(tester, '모두 확인했어요');
    await tap(tester, '다음');
    await waitFor(tester, find.text('어떻게 불러 드릴까요?'));
    await tester.enterText(find.byType(EditableText).first, name);
    await waitFor(tester, find.text('쓸 수 있는 닉네임이에요'));
    await tap(tester, '여성');
    await tap(tester, '다음');
    await tap(tester, grade);
    await tap(tester, '다음');
    await tap(tester, '은평구');
    await tap(tester, '가입 마치기');
  }

  Future<void> logout(WidgetTester tester) async {
    await tap(tester, '내 정보');
    await tap(tester, '로그아웃');
    await tap(tester, '로그아웃하기');
    await waitFor(tester, find.text('가입하고 시작하기'));
  }

  Future<void> tapField(WidgetTester tester, String label) async {
    final field = find.descendant(
      of: find.widgetWithText(AppPickField, label),
      matching: find.byType(InkWell),
    );
    await waitFor(tester, field);
    // 급수 구간이 여럿이면 마지막 구간이다.
    await tester.ensureVisible(field.last);
    await tester.pumpAndSettle();
    await tester.tap(field.last);
    await tester.pumpAndSettle();
  }

  /// B~C 구간 하나로 다음 달 1일 14:00에 모임을 올린다.
  Future<void> openMeetup(
    WidgetTester tester,
    String place, {
    int seats = 1,
  }) async {
    await waitFor(tester, find.text('언제, 어디서 치나요?'));
    await tapField(tester, '날짜');
    await tester.tap(find.byTooltip('다음 달'));
    await tester.pumpAndSettle();
    await tap(tester, '1');
    await tapField(tester, '시작');
    await tap(tester, '14:00');
    await tester.ensureVisible(find.byType(EditableText));
    await tester.enterText(find.byType(EditableText), place);
    await tap(tester, '다음');
    await tapField(tester, '높은 급수');
    await tap(tester, 'B');
    await tapField(tester, '낮은 급수');
    await tap(tester, 'C');
    for (var count = 1; count < seats; count++) {
      await tester.ensureVisible(find.byTooltip('1번째 구간 인원 늘리기'));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('1번째 구간 인원 늘리기'));
      await tester.pumpAndSettle();
    }
    await tap(tester, '다음');
    await tap(tester, '무료');
    await tap(tester, '모집 시작하기');
  }

  /// 목록을 내리며 카드를 찾아 연다.
  Future<Finder> findCard(WidgetTester tester, String place) async {
    await tap(tester, '찾기');
    await waitFor(tester, find.byType(MeetupCard));
    final card = find.widgetWithText(MeetupCard, '은평구 $place');
    await tester.scrollUntilVisible(
      card,
      300,
      maxScrolls: 200,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.pumpAndSettle();
    return card;
  }

  /// 로그아웃하고 이미 가입한 다른 회원으로 로그인한다.
  Future<void> switchTo(WidgetTester tester, String token) async {
    await logout(tester);
    kakao.token = token;
    await tap(tester, '가입하고 시작하기');
    await tester.tap(find.byType(KakaoLoginButton));
    await waitFor(tester, find.text('로그아웃'));
  }

  /// 내 모임에서 그 장소의 모임을 연다.
  Future<void> openMine(WidgetTester tester, String place) async {
    await tap(tester, '내 모임');
    final card = find.widgetWithText(MeetupCard, '은평구 $place');
    await waitFor(tester, card);
    await tester.tap(card);
    await tester.pumpAndSettle();
  }

  testWidgets('비회원이 가입해 모임을 열고 다른 회원이 찾아 본다', (tester) async {
    // 앞의 테스트와 다른 회원을 쓴다.
    final place = '체육관$id';
    final hostName = '주최${id % 100000000}';
    kakao.token = 'fake-${id}1';
    await start(tester);
    await waitFor(tester, find.text('모임 찾기'));
    // 앞의 테스트가 로그인한 채로 끝났으면 비회원으로 되돌린다.
    await tap(tester, '내 정보');
    if (find.text('로그아웃').evaluate().isNotEmpty) await logout(tester);
    await tap(tester, '찾기');

    await tester.tap(
      find.descendant(of: find.byType(AppBar), matching: find.text('모임 열기')),
    );
    await tester.pumpAndSettle();
    await signUp(tester, hostName, 'C');
    await openMeetup(tester, place);
    await waitFor(tester, find.text('모임 관리'));
    expect(find.text('은평구 $place'), findsOneWidget);
    expect(find.text('개인 · 무료 · 성별 무관'), findsOneWidget);
    expect(find.text('C 1명'), findsOneWidget);
    expect(find.text('내 급수'), findsNothing);

    // 같은 글을 다시 올리면 먼저 올린 글이 열린다.
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tester.tap(
      find.descendant(of: find.byType(AppBar), matching: find.text('모임 열기')),
    );
    await tester.pumpAndSettle();
    await openMeetup(tester, place);
    await tap(tester, '모임 보기');
    await waitFor(tester, find.text('모임 관리'));
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    // 비회원에게는 주최자가 보이지 않는다.
    await logout(tester);
    await tester.tap(await findCard(tester, place));
    await waitFor(tester, find.text('주최자의 한마디'));
    expect(find.textContaining(hostName), findsNothing);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    // 급수가 맞는 다른 회원에게는 내 자리로 보인다.
    kakao.token = 'fake-${id}2';
    await tap(tester, '내 정보');
    await tap(tester, '가입하고 시작하기');
    await signUp(tester, '손님${id % 100000000}', 'B');
    final card = await findCard(tester, place);
    expect(
      find.descendant(of: card, matching: find.text('내 급수 자리')),
      findsOneWidget,
    );
    await tester.tap(card);
    await waitFor(tester, find.text('주최자 $hostName의 한마디'));
    expect(find.text('내 급수'), findsOneWidget);
    expect(find.text('신청하기'), findsOneWidget);
  });

  testWidgets('신청하고 승인받고 취소한 뒤 다시 신청해 거절된다', (tester) async {
    final place = '신청$id';
    final host = '모임장${id % 10000000}';
    final guest = '신청자${id % 10000000}';
    final hostToken = 'fake-${id}3';
    final guestToken = 'fake-${id}4';

    await start(tester);
    await waitFor(tester, find.text('모임 찾기'));
    await tap(tester, '내 정보');
    if (find.text('로그아웃').evaluate().isNotEmpty) await logout(tester);
    await tap(tester, '찾기');

    kakao.token = hostToken;
    await tester.tap(
      find.descendant(of: find.byType(AppBar), matching: find.text('모임 열기')),
    );
    await tester.pumpAndSettle();
    await signUp(tester, host, 'C');
    await openMeetup(tester, place);
    await waitFor(tester, find.text('모임 관리'));
    await back(tester);
    await logout(tester);

    // 비회원이 신청을 누르면 가입하고 보던 글로 돌아온다.
    kakao.token = guestToken;
    await tester.tap(await findCard(tester, place));
    await tap(tester, '신청하기');
    await signUp(tester, guest, 'B');
    await waitFor(tester, find.text('주최자 $host의 한마디'));
    await tap(tester, '신청하기');
    await waitFor(tester, find.text('신청 보내기'));
    await tester.enterText(find.byType(EditableText), '잘 부탁드려요');
    await tap(tester, '신청 보내기');
    await waitFor(tester, find.text('승인을 기다리고 있어요'));
    await back(tester);

    await switchTo(tester, hostToken);
    await openMine(tester, place);
    await waitFor(tester, find.text('확인할 신청 1건'));
    await tap(tester, guest);
    await waitFor(tester, find.text('잘 부탁드려요'));
    expect(find.text('첫 참여'), findsOneWidget);
    await tap(tester, '승인');
    await waitFor(tester, find.text('참가자 1명'));
    expect(find.textContaining('B~C 1/'), findsOneWidget);
    await back(tester);

    await switchTo(tester, guestToken);
    await tap(tester, '내 모임');
    await waitFor(tester, find.text('참가 확정'));
    await openMine(tester, place);
    await waitFor(tester, find.text('B 1명 · C 1명'));
    await tap(tester, '참가 취소');
    await tap(tester, '참가 취소하기');
    await waitFor(tester, find.text('신청하기'));
    expect(find.text('C 1명'), findsOneWidget);

    // 참가를 취소해도 다시 신청할 수 있고, 거절되면 더는 신청할 수 없다.
    await tap(tester, '신청하기');
    await tap(tester, '신청 보내기');
    await waitFor(tester, find.text('승인을 기다리고 있어요'));
    await back(tester);

    await switchTo(tester, hostToken);
    await openMine(tester, place);
    await waitFor(tester, find.text('취소한 사람 1명'));
    // 취소한 사람에도 같은 이름이 있다. 위의 신청을 누른다.
    await tester.tap(find.text(guest).first);
    await tester.pumpAndSettle();
    await tap(tester, '거절');
    await tap(tester, '거절하기');
    await waitFor(tester, find.text('확인할 신청 0건'));
    await back(tester);

    await switchTo(tester, guestToken);
    await tap(tester, '내 모임');
    await waitFor(tester, find.text('함께하지 못해요'));
    await openMine(tester, place);
    await waitFor(tester, find.text('이번에는 함께하지 못해요'));
    expect(find.text('신청하기'), findsNothing);
    await back(tester);
  });

  testWidgets('마감한 뒤 모임을 취소하면 신청자에게 보인다', (tester) async {
    final place = '취소$id';
    final hostToken = 'fake-${id}5';
    final guestToken = 'fake-${id}6';
    await start(tester);
    await waitFor(tester, find.text('모임 찾기'));
    await tap(tester, '내 정보');
    if (find.text('로그아웃').evaluate().isNotEmpty) await logout(tester);
    await tap(tester, '찾기');
    kakao.token = hostToken;
    await tester.tap(
      find.descendant(of: find.byType(AppBar), matching: find.text('모임 열기')),
    );
    await tester.pumpAndSettle();
    await signUp(tester, '마감${id % 100000000}', 'C');
    await openMeetup(tester, place);
    await waitFor(tester, find.text('모임 관리'));
    await back(tester);
    await logout(tester);

    kakao.token = guestToken;
    await tester.tap(await findCard(tester, place));
    await tap(tester, '신청하기');
    await signUp(tester, '대기${id % 100000000}', 'B');
    await tap(tester, '신청하기');
    await tap(tester, '신청 보내기');
    await waitFor(tester, find.text('승인을 기다리고 있어요'));
    await back(tester);
    await logout(tester);

    kakao.token = hostToken;
    await tap(tester, '가입하고 시작하기');
    await tester.tap(find.byType(KakaoLoginButton));
    await waitFor(tester, find.text('로그아웃'));
    await tap(tester, '내 모임');
    await tap(tester, '은평구 $place');
    await tap(tester, '모집 마감하기');
    await tap(tester, '마감하기');
    await waitFor(tester, find.text('모집을 마감했어요'));
    expect(find.text('모집 마감하기'), findsNothing);
    expect(find.text('확인할 신청 1건'), findsOneWidget);
    await tap(tester, '모임 취소하기');
    expect(find.textContaining('기다리는 신청 1건도 함께 취소되고'), findsOneWidget);
    await tap(tester, '모임 취소하기');
    await waitFor(tester, find.text('취소된 모임이에요'));
    await back(tester);
    await logout(tester);

    kakao.token = guestToken;
    await tap(tester, '가입하고 시작하기');
    await tester.tap(find.byType(KakaoLoginButton));
    await waitFor(tester, find.text('로그아웃'));
    await tap(tester, '내 모임');
    await waitFor(tester, find.text('취소된 모임'));
    await tap(tester, '은평구 $place');
    await waitFor(tester, find.text('주최자가 모임을 취소했어요'));
  });

  testWidgets('글을 고치면 신청자와 참가자에게 보이고, 내보내면 다시 신청하지 못한다', (tester) async {
    final place = '수정$id';
    final moved = '옮김$id';
    final last = '끝$id';
    final joined = '참가자${id % 10000000}';
    final waiting = '대기자${id % 10000000}';
    final hostToken = 'fake-${id}7';
    final joinedToken = 'fake-${id}8';
    final waitingToken = 'fake-${id}9';

    await start(tester);
    await waitFor(tester, find.text('모임 찾기'));
    await tap(tester, '내 정보');
    if (find.text('로그아웃').evaluate().isNotEmpty) await logout(tester);
    await tap(tester, '찾기');
    kakao.token = hostToken;
    await tester.tap(
      find.descendant(of: find.byType(AppBar), matching: find.text('모임 열기')),
    );
    await tester.pumpAndSettle();
    await signUp(tester, '수정${id % 100000000}', 'C');
    await openMeetup(tester, place, seats: 2);
    await waitFor(tester, find.text('모임 관리'));
    await back(tester);

    for (final (token, name) in [
      (joinedToken, joined),
      (waitingToken, waiting),
    ]) {
      await logout(tester);
      kakao.token = token;
      await tester.tap(await findCard(tester, place));
      await tap(tester, '신청하기');
      await signUp(tester, name, 'B');
      await tap(tester, '신청하기');
      await tap(tester, '신청 보내기');
      await waitFor(tester, find.text('승인을 기다리고 있어요'));
      await back(tester);
    }

    // 한 사람만 승인하고, 시작 시각과 장소를 바꾼다.
    await switchTo(tester, hostToken);
    await openMine(tester, place);
    await waitFor(tester, find.text('확인할 신청 2건'));
    await tap(tester, joined);
    await tap(tester, '승인');
    await waitFor(tester, find.text('참가자 1명'));
    expect(find.textContaining('B~C 1/2'), findsOneWidget);
    await tap(tester, '모집 글 수정');
    await waitFor(tester, find.text('언제, 어디서 치나요?'));
    expect(find.text(place), findsOneWidget);
    await tapField(tester, '시작');
    await tap(tester, '15:00');
    await tester.ensureVisible(find.byType(EditableText));
    await tester.enterText(find.byType(EditableText), moved);
    await tap(tester, '다음');
    await waitFor(tester, find.textContaining('이미 1명을 승인했어요'));
    await tap(tester, '다음');
    await tap(tester, '수정하기');
    await waitFor(tester, find.text('일시와 장소를 바꿀까요?'));
    expect(find.textContaining('기다리는 신청자 1명과 참가자 1명에게'), findsOneWidget);
    await tap(tester, '수정하기');
    await waitFor(tester, find.text('모집 글을 수정했어요'));
    await waitFor(tester, find.text('은평구 $moved'));
    expect(find.textContaining('B~C 1/2'), findsOneWidget);
    await back(tester);

    /// 신청할 때와 지금의 값이 내 모임과 상세에 보인다.
    Future<void> seeChanges() async {
      await tap(tester, '내 모임');
      await waitFor(tester, find.text('일시와 장소가 바뀌었어요'));
      await openMine(tester, moved);
      await waitFor(tester, find.text('신청한 뒤 바뀌었어요'));
      expect(find.text('전  은평구 $place'), findsOneWidget);
      expect(find.text('지금  은평구 $moved'), findsOneWidget);
      expect(find.textContaining(RegExp('^전 .*14:00~17:00')), findsOneWidget);
      expect(find.textContaining(RegExp('^지금 .*15:00~18:00')), findsOneWidget);
    }

    await switchTo(tester, waitingToken);
    await seeChanges();
    expect(find.text('승인을 기다리고 있어요'), findsOneWidget);
    await back(tester);

    await switchTo(tester, joinedToken);
    await seeChanges();
    await tap(tester, '참가 취소');
    await waitFor(tester, find.textContaining('일시나 장소가 바뀐 모임이라'));
    await tap(tester, '참가 취소하기');
    await waitFor(tester, find.text('참가를 취소했어요'));
    await waitFor(tester, find.text('신청하기'));
    expect(find.text('신청한 뒤 바뀌었어요'), findsNothing);
    expect(find.text('C 1명'), findsOneWidget);
    await back(tester);

    // 기다리던 사람을 승인했다가 내보낸다.
    await switchTo(tester, hostToken);
    await openMine(tester, moved);
    await waitFor(tester, find.text('취소한 사람 1명'));
    expect(find.text('늦은 취소'), findsNothing);
    await tap(tester, waiting);
    await tap(tester, '승인');
    await waitFor(tester, find.text('참가자 1명'));
    await tap(tester, '내보내기');
    await tap(tester, '연락이 되지 않아요');
    await tap(tester, '내보내기');
    await waitFor(tester, find.text('내보낸 사람 1명'));
    expect(find.text('참가자 0명'), findsOneWidget);
    expect(find.text('연락이 되지 않아요'), findsOneWidget);
    expect(find.textContaining('B~C 0/2'), findsOneWidget);

    // 구간 하나를 둘로 쪼갠다.
    await tap(tester, '모집 글 수정');
    await tap(tester, '다음');
    await tapField(tester, '낮은 급수');
    await tap(tester, 'B');
    await tap(tester, '급수 구간 추가');
    await tapField(tester, '높은 급수');
    await tap(tester, 'C');
    await tapField(tester, '낮은 급수');
    await tap(tester, 'C');
    await tap(tester, '다음');
    await tap(tester, '수정하기');
    await waitFor(tester, find.text('B 0/2명 · C 0/1명'));

    /// 장소를 바꿔 저장했는데 답이 끊긴다.
    Future<void> saveWithoutReply(String place) async {
      await tap(tester, '모집 글 수정');
      await waitFor(tester, find.text('언제, 어디서 치나요?'));
      await tester.ensureVisible(find.byType(EditableText));
      await tester.enterText(find.byType(EditableText), place);
      await tap(tester, '다음');
      await tap(tester, '다음');
      lostReply.on = true;
      await tap(tester, '수정하기');
      await waitFor(tester, find.text('인터넷 연결을 확인하고 다시 시도해 주세요'));
      lostReply.on = false;
      await back(tester);
      await back(tester);
    }

    // 원래 장소로 되돌려 저장하면, 이미 바뀐 지금 글을 알려 준다.
    await saveWithoutReply('$moved가');
    await tester.enterText(find.byType(EditableText), moved);
    await tap(tester, '다음');
    await tap(tester, '다음');
    await tap(tester, '수정하기');
    await waitFor(tester, find.text('그사이 글이 바뀌었어요'));
    await tap(tester, '확인했어요');
    await waitFor(tester, find.text('$moved가'));
    await back(tester);

    // 그대로 나가면 모임 관리에 바뀐 장소가 나온다.
    await saveWithoutReply(last);
    await back(tester);
    await tap(tester, '나가기');
    await waitFor(tester, find.text('은평구 $last'));
    await back(tester);

    await switchTo(tester, waitingToken);
    await tap(tester, '내 모임');
    await waitFor(tester, find.text('참가 제외됨'));
    await openMine(tester, last);
    await waitFor(tester, find.text('주최자가 참가를 취소했어요'));
    expect(find.text('이유: 연락이 되지 않아요. 내 취소나 노쇼 기록에는 남지 않아요'), findsOneWidget);
    expect(find.text('C 1명'), findsOneWidget);
    expect(find.text('신청하기'), findsNothing);
  });
}
