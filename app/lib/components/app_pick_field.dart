import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import 'app_bottom_sheet.dart';

/// 이름표와 고른 값. 누르면 고르는 창을 연다.
class AppPickField extends StatelessWidget {
  const AppPickField({
    required this.label,
    required this.value,
    required this.onTap,
    this.hint = '',
    this.leading,
    super.key,
  });

  final String label;

  /// 아직 고르지 않았으면 `null`이다. 그때는 [hint]를 보여준다.
  final String? value;
  final String hint;
  final VoidCallback onTap;
  final Widget? leading;

  @override
  Widget build(BuildContext context) {
    final radius = BorderRadius.circular(AppRadius.md);
    final value = this.value;
    return MergeSemantics(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(label, style: AppText.section),
          const SizedBox(height: AppSpace.sm),
          Semantics(
            button: true,
            child: Material(
              color: AppColors.background,
              shape: RoundedRectangleBorder(
                borderRadius: radius,
                side: const BorderSide(color: AppColors.control),
              ),
              child: InkWell(
                onTap: onTap,
                borderRadius: radius,
                child: Padding(
                  padding: const EdgeInsets.all(AppSpace.md),
                  child: Row(
                    children: [
                      if (leading != null) ...[
                        leading!,
                        const SizedBox(width: AppSpace.md),
                      ],
                      Expanded(
                        child: Text(
                          value ?? hint,
                          style: value == null
                              ? AppText.body.copyWith(
                                  color: AppColors.textSecondary,
                                )
                              : AppText.body,
                        ),
                      ),
                      const Icon(
                        Icons.expand_more,
                        color: AppColors.brandStrong,
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// 목록에서 하나를 고른다. 고르지 않고 닫으면 `null`이다.
Future<T?> showOptionSheet<T extends Object>(
  BuildContext context, {
  required String title,
  required List<T> options,
  required String Function(T option) labelOf,
  T? selected,

  /// 고른 것이 없을 때 처음 보여줄 곳.
  T? scrollTo,
  Widget Function(T option)? leadingOf,
}) => showAppBottomSheet<T>(
  context,
  title: title,
  builder: (context) => _Options<T>(
    options: options,
    labelOf: labelOf,
    selected: selected,
    scrollTo: scrollTo,
    leadingOf: leadingOf,
  ),
);

class _Options<T extends Object> extends StatefulWidget {
  const _Options({
    required this.options,
    required this.labelOf,
    required this.selected,
    required this.scrollTo,
    required this.leadingOf,
  });

  final List<T> options;
  final String Function(T option) labelOf;
  final T? selected;
  final T? scrollTo;
  final Widget Function(T option)? leadingOf;

  @override
  State<_Options<T>> createState() => _OptionsState<T>();
}

class _OptionsState<T extends Object> extends State<_Options<T>> {
  final _target = GlobalKey();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_target.currentContext case final context?) {
        Scrollable.ensureVisible(context, alignment: 0.3);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final target = widget.selected ?? widget.scrollTo;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final option in widget.options)
          Semantics(
            key: option == target ? _target : null,
            button: true,
            selected: option == widget.selected,
            child: Material(
              color: option == widget.selected
                  ? AppColors.brandSubtle
                  : AppColors.background,
              borderRadius: BorderRadius.circular(AppRadius.md),
              child: InkWell(
                onTap: () => Navigator.pop(context, option),
                borderRadius: BorderRadius.circular(AppRadius.md),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(minHeight: AppSize.input),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: AppSpace.md,
                      vertical: AppSpace.sm,
                    ),
                    child: Row(
                      children: [
                        if (widget.leadingOf case final leadingOf?) ...[
                          ExcludeSemantics(child: leadingOf(option)),
                          const SizedBox(width: AppSpace.md),
                        ],
                        Expanded(
                          child: Text(
                            widget.labelOf(option),
                            style: AppText.body,
                          ),
                        ),
                        if (option == widget.selected)
                          const Icon(Icons.check, color: AppColors.brandStrong),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
