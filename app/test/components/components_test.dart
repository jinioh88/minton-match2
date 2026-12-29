import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:minton_match/app/theme.dart';
import 'package:minton_match/components/app_bottom_sheet.dart';
import 'package:minton_match/components/app_button.dart';
import 'package:minton_match/components/app_chip.dart';
import 'package:minton_match/components/app_toast.dart';
import 'package:minton_match/components/grade_badge.dart';
import 'package:minton_match/components/page_layout.dart';

Future<void> _pump(WidgetTester tester, Widget child) => tester.pumpWidget(
  MaterialApp(
    theme: buildAppTheme(),
    home: Scaffold(body: Center(child: child)),
  ),
);

void main() {
  testWidgets('AppButton은 처리 중이면 다시 눌리지 않는다', (tester) async {
    var taps = 0;
    await _pump(
      tester,
      AppButton(label: '저장', loading: true, onPressed: () => taps++),
    );
    await tester.tap(find.byType(AppButton));
    expect(taps, 0);
    expect(find.bySemanticsLabel('저장 처리 중'), findsOneWidget);
  });

  testWidgets('AppButton은 누를 수 없을 때만 이유를 보여준다', (tester) async {
    Widget button(VoidCallback? onPressed) =>
        AppButton(label: '저장', disabledReason: '이유', onPressed: onPressed);
    await _pump(tester, button(null));
    expect(find.text('이유'), findsOneWidget);
    await _pump(tester, button(() {}));
    expect(find.text('이유'), findsNothing);
  });

  testWidgets('버튼과 칩의 누르는 영역이 44 이상이다', (tester) async {
    for (final kind in AppButtonKind.values) {
      await _pump(tester, AppButton(label: '가', kind: kind, onPressed: () {}));
      expect(
        tester.getSize(find.byType(FilledButton)).height,
        greaterThanOrEqualTo(AppSize.touch),
      );
    }
    await _pump(tester, AppChip(label: '가', selected: false, onTap: () {}));
    final size = tester.getSize(find.byType(AppChip));
    expect(size.shortestSide, greaterThanOrEqualTo(AppSize.touch));
  });

  testWidgets('AppChip은 선택 상태를 읽어 준다', (tester) async {
    final semantics = tester.ensureSemantics();
    await _pump(tester, AppChip(label: '여성', selected: true, onTap: () {}));
    expect(
      tester.getSemantics(find.text('여성')),
      isSemantics(label: '여성', isButton: true, isSelected: true),
    );
    semantics.dispose();
  });

  testWidgets('GradeBadge는 초심을 초심으로 읽는다', (tester) async {
    final semantics = tester.ensureSemantics();
    await _pump(tester, const GradeBadge(Grade.beginner));
    expect(find.bySemanticsLabel(RegExp('초심')), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('확인 창은 실행을 골랐을 때만 true다', (tester) async {
    bool? result;
    await _pump(
      tester,
      Builder(
        builder: (context) => TextButton(
          onPressed: () async => result = await showConfirmSheet(
            context,
            title: '제목',
            message: '내용',
            confirmLabel: '실행',
          ),
          child: const Text('열기'),
        ),
      ),
    );
    for (final (label, expected) in [('실행', true), ('그대로 두기', false)]) {
      await tester.tap(find.text('열기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text(label));
      await tester.pumpAndSettle();
      expect(result, expected);
    }
    await tester.tap(find.text('열기'));
    await tester.pumpAndSettle();
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    expect(result, isFalse);
  });

  testWidgets('토스트가 보였다 사라진다', (tester) async {
    await _pump(
      tester,
      Builder(
        builder: (context) => TextButton(
          onPressed: () => showAppToast(context, '저장했어요'),
          child: const Text('열기'),
        ),
      ),
    );
    await tester.tap(find.text('열기'));
    await tester.pumpAndSettle();
    expect(find.text('저장했어요'), findsOneWidget);
    await tester.pump(const Duration(seconds: 10));
    await tester.pumpAndSettle();
    expect(find.text('저장했어요'), findsNothing);
  });

  testWidgets('토스트가 떠 있어도, 키보드가 올라와도 아래 버튼을 누를 수 있다', (tester) async {
    addTearDown(tester.view.reset);
    var taps = 0;
    await tester.pumpWidget(
      MaterialApp(
        theme: buildAppTheme(),
        home: PageLayout(
          footer: AppButton(label: '다음', onPressed: () => taps++),
          children: [
            Builder(
              builder: (context) => TextButton(
                onPressed: () => showAppToast(context, '저장했어요'),
                child: const Text('열기'),
              ),
            ),
          ],
        ),
      ),
    );
    await tester.tap(find.text('열기'));
    await tester.pumpAndSettle();
    Rect button() => tester.getRect(find.byType(AppButton));
    expect(tester.getRect(find.text('저장했어요')).bottom, lessThan(button().top));
    await tester.tap(find.text('다음'));
    expect(taps, 1);

    tester.view.viewInsets = const FakeViewPadding(bottom: 900);
    await tester.pumpAndSettle();
    final keyboardTop =
        (tester.view.physicalSize.height - 900) / tester.view.devicePixelRatio;
    expect(button().bottom, lessThanOrEqualTo(keyboardTop));
  });
}
