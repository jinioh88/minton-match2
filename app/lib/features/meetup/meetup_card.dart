import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_tag.dart';
import 'grade_line.dart';
import 'meetup.dart';
import 'slot_row.dart';

/// 모집 글 카드. [onTap]이 없으면 미리보기다.
class MeetupCard extends StatelessWidget {
  const MeetupCard({
    required this.meetup,
    this.tag,
    this.note,
    this.onTap,
    super.key,
  });

  final Meetup meetup;

  /// 내 모임에서 내 상태를 보여준다. 없으면 `내 급수 자리`나 `초보 환영`이 나온다.
  final AppTag? tag;

  /// 장소 아래에 더하는 한 줄. 신청한 뒤 바뀐 것을 알린다.
  final String? note;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final radius = BorderRadius.circular(AppRadius.lg);
    final secondary = AppText.bodySmall.copyWith(
      color: AppColors.textSecondary,
    );
    return MergeSemantics(
      child: Semantics(
        button: onTap != null,
        child: Material(
          color: AppColors.background,
          shape: RoundedRectangleBorder(
            borderRadius: radius,
            side: const BorderSide(color: AppColors.divider),
          ),
          child: InkWell(
            onTap: onTap,
            borderRadius: radius,
            child: Padding(
              padding: const EdgeInsets.all(AppSpace.lg),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Wrap(
                    alignment: WrapAlignment.spaceBetween,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    spacing: AppSpace.sm,
                    runSpacing: AppSpace.xs,
                    children: [
                      Text(meetup.period, style: AppText.cardTitle),
                      if (tag case final tag?)
                        tag
                      else if (meetup.forMe)
                        const AppTag('내 급수 자리', kind: AppTagKind.mine)
                      else if (meetup.beginnerSeatsLeft > 0)
                        const AppTag('초보 환영'),
                    ],
                  ),
                  Text(meetup.location, style: AppText.body),
                  if (note case final note?)
                    Text(
                      note,
                      style: AppText.body.copyWith(fontWeight: FontWeight.w700),
                    ),
                  const SizedBox(height: AppSpace.md),
                  GradeLine(
                    composition: meetup.composition,
                    slots: meetup.slots,
                  ),
                  const SizedBox(height: AppSpace.md),
                  Text(
                    [
                      for (final slot in meetup.slots)
                        '${slot.label} ${seatsLabel(slot)}',
                    ].join(' · '),
                    style: secondary,
                  ),
                  Text(
                    '${meetup.type.label} · ${meetup.fee}',
                    style: secondary,
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
