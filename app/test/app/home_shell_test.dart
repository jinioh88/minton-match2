import 'dart:ui' show Tristate;

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:minton_match/app/minton_app.dart';

const _tabs = {'찾기': '모임 찾기', '내 모임': '내 모임', '채팅': '채팅', '내 정보': '내 정보'};

Finder _tab(String label) =>
    find.descendant(of: find.byType(NavigationBar), matching: find.text(label));

Finder _title(String title) =>
    find.descendant(of: find.byType(AppBar), matching: find.text(title));

Future<void> _pumpApp(WidgetTester tester) async {
  await tester.pumpWidget(const ProviderScope(child: MintonApp()));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('처음에는 찾기 화면이 열린다', (tester) async {
    await _pumpApp(tester);

    expect(_title('모임 찾기'), findsOneWidget);
  });

  testWidgets('탭을 누르면 해당 화면이 열린다', (tester) async {
    await _pumpApp(tester);

    for (final MapEntry(key: label, value: title)
        in _tabs.entries.toList().reversed) {
      await tester.tap(_tab(label));
      await tester.pumpAndSettle();
      expect(_title(title), findsOneWidget, reason: '$label 탭');
    }
  });

  testWidgets('화면 낭독기가 탭 이름과 선택 상태를 읽는다', (tester) async {
    final semantics = tester.ensureSemantics();
    await _pumpApp(tester);

    for (final label in _tabs.keys) {
      final node = tester.getSemantics(_tab(label));
      expect(node.label, contains(label));
      expect(
        node.flagsCollection.isSelected,
        label == '찾기' ? Tristate.isTrue : Tristate.isFalse,
      );
    }
    semantics.dispose();
  });

  testWidgets('작은 화면에서 글자를 두 배로 키워도 넘치지 않는다', (tester) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await _pumpApp(tester);

    for (final label in _tabs.keys) {
      await tester.tap(_tab(label));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull, reason: '$label 탭');
    }
  });

  testWidgets('테마가 디자인 토큰의 값을 쓴다', (tester) async {
    await _pumpApp(tester);

    final theme = Theme.of(tester.element(find.byType(NavigationBar)));
    expect(theme.colorScheme.primary, AppColors.brand);
    expect(theme.scaffoldBackgroundColor, AppColors.background);
    expect(theme.textTheme.bodyLarge?.fontSize, AppText.body.fontSize);
    expect(theme.textTheme.bodyLarge?.fontFamily, 'Pretendard');
  });
}
