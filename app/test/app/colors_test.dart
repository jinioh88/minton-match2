import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:minton_match/app/theme.dart';
import 'package:minton_match/components/app_button.dart';
import 'package:minton_match/components/app_chip.dart';
import 'package:minton_match/components/app_toast.dart';
import 'package:minton_match/components/grade_badge.dart';

double _contrast(Color a, Color b) {
  final (x, y) = (a.computeLuminance(), b.computeLuminance());
  return x > y ? (x + 0.05) / (y + 0.05) : (y + 0.05) / (x + 0.05);
}

/// 화면에 실제로 그려진 글자색.
Color _textColor(WidgetTester tester, String text) => tester
    .renderObject<RenderParagraph>(
      find.descendant(of: find.text(text), matching: find.byType(RichText)),
    )
    .text
    .style!
    .color!;

Future<void> _pump(WidgetTester tester, Widget child) => tester.pumpWidget(
  MaterialApp(
    theme: buildAppTheme(),
    home: Scaffold(body: Center(child: child)),
  ),
);

/// 글자는 4.5, 아이콘과 테두리는 3 이상이어야 읽힌다(WCAG AA).
void main() {
  test('테마의 색이 바탕 위에서 읽힌다', () {
    final colors = buildAppTheme().colorScheme;
    for (final (name, front, back) in [
      ('primary', colors.primary, colors.surface),
      ('secondary', colors.secondary, colors.surface),
      ('onPrimary', colors.onPrimary, colors.primary),
      ('onSecondary', colors.onSecondary, colors.secondary),
      (
        'onPrimaryContainer',
        colors.onPrimaryContainer,
        colors.primaryContainer,
      ),
      ('onError', colors.onError, colors.error),
      ('onSurface', colors.onSurface, colors.surface),
      ('onSurfaceVariant', colors.onSurfaceVariant, colors.surface),
      ('고른 탭', colors.primary, AppColors.brandSubtle),
      ('내 자리 태그', AppColors.text, AppColors.highlight),
      ('내 급수 구간의 설명', AppColors.textSecondary, AppColors.highlightSubtle),
      ('구간의 설명', AppColors.textSecondary, AppColors.surface),
      ('부정 태그', AppColors.danger, AppColors.dangerSubtle),
      ('고른 급수의 설명', AppColors.textSecondary, AppColors.brandSubtle),
    ]) {
      expect(_contrast(front, back), greaterThanOrEqualTo(4.5), reason: name);
    }
    expect(_contrast(colors.outline, colors.surface), greaterThanOrEqualTo(3));
    expect(
      _contrast(AppColors.control, AppColors.background),
      greaterThanOrEqualTo(3),
      reason: '빈자리의 점선',
    );
    expect(
      _contrast(AppColors.brandStrong, AppColors.divider),
      greaterThanOrEqualTo(3),
      reason: '진행 표시',
    );
  });

  testWidgets('버튼과 고른 칩의 글자가 읽힌다', (tester) async {
    for (final (kind, back) in [
      (AppButtonKind.primary, AppColors.brand),
      (AppButtonKind.secondary, AppColors.surface),
      (AppButtonKind.danger, AppColors.dangerSubtle),
    ]) {
      await _pump(tester, AppButton(label: '가', kind: kind, onPressed: () {}));
      await tester.pumpAndSettle();
      expect(
        _contrast(_textColor(tester, '가'), back),
        greaterThanOrEqualTo(4.5),
        reason: kind.name,
      );
    }
    await _pump(tester, AppChip(label: '나', selected: true, onTap: () {}));
    expect(
      _contrast(_textColor(tester, '나'), AppColors.brand),
      greaterThanOrEqualTo(4.5),
    );
  });

  testWidgets('급수 글자가 읽힌다', (tester) async {
    for (final grade in Grade.values) {
      await _pump(tester, GradeBadge(grade));
      expect(
        _contrast(_textColor(tester, grade.short), grade.background),
        greaterThanOrEqualTo(4.5),
        reason: grade.label,
      );
    }
  });

  testWidgets('토스트 글자가 읽힌다', (tester) async {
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
    final back = tester
        .widget<SnackBar>(find.byType(SnackBar))
        .backgroundColor!;
    expect(
      _contrast(_textColor(tester, '저장했어요'), back),
      greaterThanOrEqualTo(4.5),
    );
  });
}
