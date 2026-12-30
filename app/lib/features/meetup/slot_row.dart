import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_tag.dart';
import 'meetup.dart';

/// 급수 구간과 남은 자리. [blockedReason]은 내 급수인데 갈 수 없는 이유다.
class SlotRow extends StatelessWidget {
  const SlotRow({required this.slot, this.blockedReason, super.key});

  final MeetupSlot slot;
  final String? blockedReason;

  @override
  Widget build(BuildContext context) {
    final secondary = AppText.bodySmall.copyWith(
      color: AppColors.textSecondary,
    );
    return MergeSemantics(
      child: Container(
        padding: const EdgeInsets.all(AppSpace.md),
        decoration: BoxDecoration(
          color: slot.forMe ? AppColors.highlightSubtle : AppColors.surface,
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Wrap(
              alignment: WrapAlignment.spaceBetween,
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: AppSpace.sm,
              runSpacing: AppSpace.xs,
              children: [
                Text.rich(
                  TextSpan(
                    children: [
                      TextSpan(text: slot.label, style: AppText.section),
                      TextSpan(
                        text: '  ${slot.capacity}명 모집',
                        style: secondary,
                      ),
                    ],
                  ),
                ),
                Wrap(
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: AppSpace.sm,
                  children: [
                    if (slot.forMe) const AppTag('내 급수', kind: AppTagKind.mine),
                    Text(seatsLabel(slot), style: AppText.section),
                  ],
                ),
              ],
            ),
            if (blockedReason case final reason?)
              Text(reason, style: secondary),
          ],
        ),
      ),
    );
  }
}

String seatsLabel(MeetupSlot slot) =>
    slot.seatsLeft > 0 ? '${slot.seatsLeft}자리' : '마감';
