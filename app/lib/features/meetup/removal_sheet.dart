import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import 'participation.dart';

/// 참가자를 내보낼 이유를 고르게 한다. 그만두면 `null`이다.
///
/// 모집 중([open])이 아니면 자리가 나도 새 신청을 받을 수 없다.
Future<RemovalReason?> showRemovalSheet(
  BuildContext context, {
  required String nickname,
  required bool open,
}) async {
  final chosen = ValueNotifier<RemovalReason?>(null);
  final confirmed = await showAppBottomSheet<RemovalReason>(
    context,
    title: '$nickname 님을 내보낼까요?',
    builder: (_) => ValueListenableBuilder(
      valueListenable: chosen,
      builder: (_, value, _) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final reason in RemovalReason.values)
            _Reason(
              label: reason.label,
              selected: reason == value,
              onTap: () => chosen.value = reason,
            ),
          const SizedBox(height: AppSpace.md),
          Text(
            '되돌릴 수 없고, 상대는 이 모임에 다시 신청할 수 없어요. '
            '고른 이유는 상대에게 보여요. '
            '${open ? '자리는 다시 열려요' : '모집이 마감돼 새 신청은 받을 수 없어요'}',
            style: AppText.body,
          ),
        ],
      ),
    ),
    footerBuilder: (context) => ValueListenableBuilder(
      valueListenable: chosen,
      builder: (_, value, _) => Row(
        children: [
          Expanded(
            child: AppButton(
              label: '그대로 두기',
              kind: AppButtonKind.secondary,
              onPressed: () => Navigator.pop(context),
            ),
          ),
          const SizedBox(width: AppSpace.sm),
          Expanded(
            child: AppButton(
              label: value == null ? '이유를 골라 주세요' : '내보내기',
              kind: AppButtonKind.danger,
              onPressed: value == null
                  ? null
                  : () => Navigator.pop(context, value),
            ),
          ),
        ],
      ),
    ),
  );
  return confirmed;
}

class _Reason extends StatelessWidget {
  const _Reason({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    inMutuallyExclusiveGroup: true,
    checked: selected,
    child: Material(
      color: selected ? AppColors.brandSubtle : AppColors.background,
      borderRadius: BorderRadius.circular(AppRadius.md),
      child: InkWell(
        onTap: onTap,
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
                Expanded(child: Text(label, style: AppText.body)),
                Icon(
                  selected
                      ? Icons.radio_button_checked
                      : Icons.radio_button_unchecked,
                  color: selected ? AppColors.brandStrong : AppColors.control,
                ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}
