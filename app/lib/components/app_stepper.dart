import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 인원을 하나씩 줄이고 늘린다. 최소와 최대에서는 버튼을 막는다.
class AppStepper extends StatelessWidget {
  const AppStepper({
    required this.label,
    required this.value,
    required this.min,
    required this.max,
    required this.onChanged,
    super.key,
  });

  /// 화면 낭독기가 무엇의 인원인지 읽는 이름.
  final String label;
  final int value;
  final int min;
  final int max;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) {
    Widget button(IconData icon, String name, int next) => IconButton(
      tooltip: '$label $name',
      onPressed: next < min || next > max ? null : () => onChanged(next),
      icon: Icon(icon),
      style: IconButton.styleFrom(
        fixedSize: const Size.square(AppSize.touch),
        backgroundColor: AppColors.surface,
        disabledBackgroundColor: AppColors.disabled,
        foregroundColor: AppColors.text,
        disabledForegroundColor: AppColors.disabledText,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
      ),
    );
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        button(Icons.remove, '줄이기', value - 1),
        ConstrainedBox(
          constraints: const BoxConstraints(minWidth: AppSize.input),
          child: Semantics(
            label: '$label $value명',
            liveRegion: true,
            excludeSemantics: true,
            child: Text(
              '$value명',
              style: AppText.button,
              textAlign: TextAlign.center,
            ),
          ),
        ),
        button(Icons.add, '늘리기', value + 1),
      ],
    );
  }
}
