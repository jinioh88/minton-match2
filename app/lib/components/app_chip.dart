import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

class AppChip extends StatelessWidget {
  const AppChip({
    required this.label,
    required this.selected,
    required this.onTap,
    this.opensSheet = false,
    super.key,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  /// 누르면 고르는 창이 열린다는 화살표를 붙인다.
  final bool opensSheet;

  @override
  Widget build(BuildContext context) {
    final color = selected ? AppColors.textOnBrand : AppColors.text;
    final text = Text(
      label,
      style: AppText.bodySmall.copyWith(
        fontWeight: AppText.button.fontWeight,
        color: color,
      ),
    );
    return Semantics(
      button: true,
      selected: selected,
      child: Material(
        color: selected ? AppColors.brand : AppColors.surface,
        borderRadius: BorderRadius.circular(AppRadius.full),
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(AppRadius.full),
          child: ConstrainedBox(
            constraints: const BoxConstraints(
              minHeight: AppSize.touch,
              minWidth: AppSize.touch,
            ),
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: AppSpace.lg,
                vertical: AppSpace.sm,
              ),
              child: Center(
                widthFactor: 1,
                heightFactor: 1,
                child: opensSheet
                    ? Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Flexible(child: text),
                          const SizedBox(width: AppSpace.xs),
                          Icon(
                            Icons.expand_more,
                            size: AppSpace.xl,
                            color: color,
                          ),
                        ],
                      )
                    : text,
              ),
            ),
          ),
        ),
      ),
    );
  }
}
