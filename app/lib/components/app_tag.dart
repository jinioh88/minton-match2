import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

enum AppTagKind { basic, mine, done, negative }

/// 상태를 한두 단어로 적는다.
class AppTag extends StatelessWidget {
  const AppTag(this.label, {this.kind = AppTagKind.basic, super.key});

  final String label;
  final AppTagKind kind;

  @override
  Widget build(BuildContext context) {
    final (background, foreground) = switch (kind) {
      AppTagKind.basic => (AppColors.surface, AppColors.text),
      AppTagKind.mine => (AppColors.highlight, AppColors.text),
      AppTagKind.done => (AppColors.brand, AppColors.textOnBrand),
      AppTagKind.negative => (AppColors.dangerSubtle, AppColors.danger),
    };
    return DecoratedBox(
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(AppRadius.sm),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpace.sm,
          vertical: AppSpace.xs,
        ),
        child: Text(label, style: AppText.caption.copyWith(color: foreground)),
      ),
    );
  }
}
