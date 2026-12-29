import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 디자인 토큰을 Material 테마로 옮긴다. 밝은 화면만 지원한다.
ThemeData buildAppTheme() {
  const colors = ColorScheme.light(
    // Material 위젯은 primary를 흰 바탕의 글자와 테두리에도 쓴다. 밝은 brand는
    // 읽히지 않으므로 면을 채우는 컴포넌트에서만 직접 쓴다.
    primary: AppColors.brandStrong,
    onPrimary: AppColors.textOnDark,
    primaryContainer: AppColors.brandSubtle,
    onPrimaryContainer: AppColors.brandDeep,
    secondary: AppColors.brandStrong,
    onSecondary: AppColors.textOnDark,
    secondaryContainer: AppColors.brandSubtle,
    onSecondaryContainer: AppColors.brandDeep,
    error: AppColors.danger,
    onError: AppColors.textOnDark,
    surface: AppColors.background,
    onSurface: AppColors.text,
    onSurfaceVariant: AppColors.textSecondary,
    outline: AppColors.control,
    outlineVariant: AppColors.divider,
    scrim: AppColors.scrim,
  );

  return ThemeData(
    colorScheme: colors,
    fontFamily: AppText.body.fontFamily,
    scaffoldBackgroundColor: AppColors.background,
    textTheme: const TextTheme(
      displaySmall: AppText.display,
      titleLarge: AppText.title,
      titleMedium: AppText.cardTitle,
      titleSmall: AppText.section,
      bodyLarge: AppText.body,
      bodyMedium: AppText.bodySmall,
      labelLarge: AppText.button,
      labelMedium: AppText.caption,
    ).apply(bodyColor: AppColors.text, displayColor: AppColors.text),
    appBarTheme: AppBarTheme(
      backgroundColor: AppColors.background,
      foregroundColor: AppColors.text,
      surfaceTintColor: AppColors.background,
      titleTextStyle: AppText.title.copyWith(color: AppColors.text),
      titleSpacing: AppSpace.xl,
      centerTitle: false,
    ),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: AppColors.background,
      indicatorColor: AppColors.brandSubtle,
      labelTextStyle: WidgetStateProperty.resolveWith(
        (states) => AppText.caption.copyWith(color: _tabColor(states)),
      ),
      iconTheme: WidgetStateProperty.resolveWith(
        (states) => IconThemeData(color: _tabColor(states)),
      ),
    ),
  );
}

Color _tabColor(Set<WidgetState> states) =>
    states.contains(WidgetState.selected)
    ? AppColors.brandStrong
    : AppColors.textSecondary;
