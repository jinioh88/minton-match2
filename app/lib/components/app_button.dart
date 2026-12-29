import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

enum AppButtonKind { primary, secondary, danger }

/// 화면 너비를 채우는 버튼. 누를 수 없으면 [disabledReason]을 위에 보여준다.
class AppButton extends StatelessWidget {
  const AppButton({
    required this.label,
    required this.onPressed,
    this.kind = AppButtonKind.primary,
    this.loading = false,
    this.disabledReason,
    super.key,
  });

  final String label;
  final VoidCallback? onPressed;
  final AppButtonKind kind;

  /// 처리 중에는 다시 누를 수 없다.
  final bool loading;
  final String? disabledReason;

  @override
  Widget build(BuildContext context) {
    final (background, foreground) = switch (kind) {
      AppButtonKind.primary => (AppColors.brand, AppColors.textOnBrand),
      AppButtonKind.secondary => (AppColors.surface, AppColors.text),
      AppButtonKind.danger => (AppColors.dangerSubtle, AppColors.danger),
    };
    final button = FilledButton(
      onPressed: loading ? null : onPressed,
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(AppSize.button),
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpace.lg,
          vertical: AppSpace.md,
        ),
        backgroundColor: background,
        foregroundColor: foreground,
        disabledBackgroundColor: loading ? background : AppColors.disabled,
        disabledForegroundColor: loading ? foreground : AppColors.disabledText,
        textStyle: AppText.button,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
      ),
      child: loading
          ? SizedBox.square(
              dimension: AppSpace.xxl,
              child: CircularProgressIndicator(
                strokeWidth: AppSpace.xs / 2,
                color: foreground,
                semanticsLabel: '$label 처리 중',
              ),
            )
          : Text(label, textAlign: TextAlign.center),
    );
    final reason = disabledReason;
    if (reason == null || loading || onPressed != null) return button;
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          reason,
          style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: AppSpace.sm),
        button,
      ],
    );
  }
}
