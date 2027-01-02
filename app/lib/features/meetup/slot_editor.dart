import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_chip.dart';
import '../../components/app_pick_field.dart';
import '../../components/app_stepper.dart';
import '../../components/grade_badge.dart';
import 'meetup_draft.dart';

/// 급수 구간 하나의 급수와 인원. 높은 급수를 왼쪽에 둔다.
class SlotEditor extends StatelessWidget {
  const SlotEditor({
    required this.index,
    required this.slot,
    required this.onChanged,
    this.onRemove,
    super.key,
  });

  final int index;
  final SlotDraft slot;
  final VoidCallback onChanged;

  /// 구간이 하나뿐이면 지울 수 없다.
  final VoidCallback? onRemove;

  Future<void> _pick(BuildContext context, {required bool high}) async {
    final grade = await showOptionSheet<Grade>(
      context,
      title: high ? '높은 급수' : '낮은 급수',
      options: Grade.values.reversed.toList(),
      selected: high ? slot.high : slot.low,
      labelOf: (grade) => grade.label,
      leadingOf: GradeBadge.new,
    );
    if (grade == null) return;
    if (high) {
      slot.high = grade;
      slot.low ??= grade;
    } else {
      slot.low = grade;
    }
    onChanged();
  }

  @override
  Widget build(BuildContext context) => Container(
    margin: const EdgeInsets.only(top: AppSpace.md),
    padding: const EdgeInsets.all(AppSpace.md),
    decoration: BoxDecoration(
      border: Border.all(color: AppColors.divider),
      borderRadius: BorderRadius.circular(AppRadius.lg),
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (final high in [true, false]) ...[
              if (!high) const SizedBox(width: AppSpace.sm),
              Expanded(
                child: AppPickField(
                  label: high ? '높은 급수' : '낮은 급수',
                  value: (high ? slot.high : slot.low)?.label,
                  hint: '고르기',
                  onTap: () => _pick(context, high: high),
                ),
              ),
            ],
          ],
        ),
        const SizedBox(height: AppSpace.md),
        Wrap(
          alignment: WrapAlignment.spaceBetween,
          spacing: AppSpace.sm,
          runSpacing: AppSpace.sm,
          children: [
            AppStepper(
              label: '${index + 1}번째 구간 인원',
              value: slot.capacity,
              min: slot.taken > 1 ? slot.taken : 1,
              max: maxSlotCapacity,
              onChanged: (value) {
                slot.capacity = value;
                onChanged();
              },
            ),
            if (slot.taken == 0)
              if (onRemove case final onRemove?)
                Semantics(
                  label: '${index + 1}번째 구간',
                  child: AppChip(label: '삭제', selected: false, onTap: onRemove),
                ),
          ],
        ),
        if (slot.taken > 0) ...[
          const SizedBox(height: AppSpace.sm),
          Text(
            [
              '이미 ${slot.taken}명을 승인했어요',
              if (onRemove != null) '승인한 사람이 있어 지울 수 없어요',
            ].join('. '),
            style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
          ),
        ],
      ],
    ),
  );
}
