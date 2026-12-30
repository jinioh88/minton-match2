import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:minton_match/app/theme.dart';
import 'package:minton_match/components/app_stepper.dart';
import 'package:minton_match/components/app_tag.dart';
import 'package:minton_match/components/grade_badge.dart';
import 'package:minton_match/features/meetup/grade_line.dart';
import 'package:minton_match/features/meetup/meetup.dart';
import 'package:minton_match/features/meetup/meetup_calendar.dart';
import 'package:minton_match/features/meetup/meetup_card.dart';

import '../../support/fake_api.dart';

Future<void> _pump(WidgetTester tester, Widget child) => tester.pumpWidget(
  MaterialApp(
    theme: buildAppTheme(),
    home: Scaffold(body: SingleChildScrollView(child: child)),
  ),
);

MeetupCard _card(Map<String, dynamic> changes) =>
    MeetupCard(meetup: Meetup.fromJson(meetupJson(changes)), onTap: () {});

int _yellow(WidgetTester tester) => tester
    .widgetList<VacancyBadge>(find.byType(VacancyBadge))
    .where((badge) => badge.mine)
    .length;

void main() {
  testWidgets('AppStepper는 최소와 최대에서 막힌다', (tester) async {
    final changes = <int>[];
    Future<void> show(int value) => _pump(
      tester,
      AppStepper(
        label: '인원',
        value: value,
        min: 1,
        max: 3,
        onChanged: changes.add,
      ),
    );
    IconButton button(IconData icon) => tester.widget(
      find.ancestor(of: find.byIcon(icon), matching: find.byType(IconButton)),
    );
    await show(1);
    expect(button(Icons.remove).onPressed, isNull);
    await tester.tap(find.byTooltip('인원 늘리기'));
    expect(changes, [2]);
    expect(
      tester.getSize(find.byTooltip('인원 늘리기')).shortestSide,
      greaterThanOrEqualTo(AppSize.touch),
    );
    await show(3);
    expect(button(Icons.add).onPressed, isNull);
  });

  testWidgets('급수 줄은 높은 급수부터 놓이고 한 문장으로 읽힌다', (tester) async {
    final semantics = tester.ensureSemantics();
    final meetup = Meetup.fromJson(meetupJson());
    await _pump(
      tester,
      GradeLine(composition: meetup.composition, slots: meetup.slots),
    );
    expect(
      tester
          .widgetList<GradeBadge>(find.byType(GradeBadge))
          .map((badge) => badge.grade),
      [Grade.b, Grade.c, Grade.c, Grade.c, Grade.d],
    );
    expect(find.byType(VacancyBadge), findsNWidgets(6));
    expect(find.bySemanticsLabel('B 1명, C 3명, D 1명, 빈자리 6개'), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('14개를 넘으면 급수별로 묶는다', (tester) async {
    Future<void> show(int vacancies) {
      final meetup = Meetup.fromJson(
        meetupJson({
          'slots': [slotJson('C', 'B', vacancies)],
        }),
      );
      return _pump(
        tester,
        GradeLine(composition: meetup.composition, slots: meetup.slots),
      );
    }

    await show(9);
    expect(find.byType(VacancyBadge), findsNWidgets(9));
    await show(10);
    expect(find.byType(VacancyBadge), findsOneWidget);
    expect(find.text('×10'), findsOneWidget);
    expect(find.text('×3'), findsOneWidget);
  });

  testWidgets('노란색은 내가 갈 수 있는 자리에만 나온다', (tester) async {
    await _pump(
      tester,
      _card({
        'forMe': true,
        'slots': [
          slotJson('C', 'B', 4, forMe: true),
          slotJson('BEGINNER', 'D', 2, forMe: false),
        ],
      }),
    );
    expect(_yellow(tester), 4);
    expect(find.text('내 급수 자리'), findsOneWidget);
    expect(find.text('초보 환영'), findsNothing);

    await _pump(tester, _card({}));
    expect(_yellow(tester), 0);
  });

  testWidgets('초보 환영은 초심 자리가 남았을 때만 나온다', (tester) async {
    await _pump(tester, _card({}));
    expect(find.text('초보 환영'), findsOneWidget);
    await _pump(
      tester,
      _card({'beginnerWelcome': true, 'beginnerSeatsLeft': 0}),
    );
    expect(find.byType(AppTag), findsNothing);
  });

  testWidgets('카드에 남은 자리와 참가비가 보인다', (tester) async {
    await _pump(
      tester,
      _card({
        'feeWon': null,
        'slots': [
          slotJson('B', 'B', 4, seatsLeft: 0),
          slotJson('BEGINNER', 'D', 2),
        ],
      }),
    );
    expect(find.text('목 12/31 14:00~17:00'), findsOneWidget);
    expect(find.text('은평구 한빛체육관'), findsOneWidget);
    expect(find.text('B 마감 · D~초심 2자리'), findsOneWidget);
    expect(find.text('개인 · 참가비 미입력'), findsOneWidget);
  });

  testWidgets('달력은 오늘부터 60일 뒤까지만 고를 수 있다', (tester) async {
    final semantics = tester.ensureSemantics();
    final picked = <DateTime>[];
    await _pump(
      tester,
      MeetupCalendar(
        today: DateTime.utc(2026, 12, 30),
        selected: null,
        counts: {DateTime.utc(2026, 12, 31): 2},
        onSelected: picked.add,
      ),
    );
    expect(find.text('2026년 12월'), findsOneWidget);
    expect(find.bySemanticsLabel('12월 31일 목요일, 모임 2개'), findsOneWidget);
    await tester.tap(find.text('29'));
    expect(picked, isEmpty);
    await tester.tap(find.text('30'));
    expect(picked, [DateTime.utc(2026, 12, 30)]);

    IconButton arrow(String name) => tester.widget(
      find.ancestor(
        of: find.byIcon(
          name == '이전 달' ? Icons.chevron_left : Icons.chevron_right,
        ),
        matching: find.byType(IconButton),
      ),
    );
    expect(arrow('이전 달').onPressed, isNull);
    await tester.tap(find.byTooltip('다음 달'));
    await tester.pump();
    expect(find.text('2027년 1월'), findsOneWidget);
    // 2027년 1월 1일은 금요일이다.
    expect(find.bySemanticsLabel('1월 1일 금요일'), findsOneWidget);
    await tester.tap(find.byTooltip('다음 달'));
    await tester.pump();
    // 60일 뒤는 2월 28일이고 그 뒤 달은 없다.
    expect(arrow('다음 달').onPressed, isNull);
    await tester.tap(find.text('28'));
    expect(picked.last, DateTime.utc(2027, 2, 28));
    semantics.dispose();
  });

  testWidgets('카드는 좁은 화면에서 글자를 키워도 넘치지 않는다', (tester) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await _pump(
      tester,
      _card({
        'forMe': true,
        'slots': [slotJson('BEGINNER', 'S', 20, forMe: true)],
        'placeName': '아주긴이름의체육관' * 3,
      }),
    );
    expect(tester.takeException(), isNull);
  });
}
