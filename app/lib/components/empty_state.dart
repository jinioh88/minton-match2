import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 보여줄 것이 없을 때 상황, 이유, 할 수 있는 일을 함께 보여준다.
class EmptyState extends StatelessWidget {
  const EmptyState({
    required this.title,
    required this.message,
    this.note,
    this.actions = const [],
    super.key,
  });

  final String title;
  final String message;

  /// 아래에 따로 적는 설명.
  final String? note;
  final List<Widget> actions;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const SizedBox(height: AppSpace.lg),
      Semantics(header: true, child: Text(title, style: AppText.display)),
      const SizedBox(height: AppSpace.sm),
      Text(
        message,
        style: AppText.body.copyWith(color: AppColors.textSecondary),
      ),
      if (note case final note?) ...[
        const SizedBox(height: AppSpace.sm),
        Text(note, style: AppText.body),
      ],
      const SizedBox(height: AppSpace.xl),
      for (final action in actions) ...[
        action,
        const SizedBox(height: AppSpace.md),
      ],
    ],
  );
}
