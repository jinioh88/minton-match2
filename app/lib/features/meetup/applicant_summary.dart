import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_tag.dart';
import '../../components/grade_badge.dart';
import 'participation.dart';

/// 신청자의 급수와 참여, 노쇼, 함께 친 횟수. 노쇼가 있어도 색으로 강조하지 않는다.
class ApplicantSummary extends StatelessWidget {
  const ApplicantSummary({required this.applicant, super.key});

  final Applicant applicant;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Row(
        children: [
          GradeBadge(applicant.currentGrade),
          const SizedBox(width: AppSpace.md),
          Expanded(child: Text(applicant.nickname, style: AppText.display)),
        ],
      ),
      const SizedBox(height: AppSpace.xs),
      Text(
        '${applicant.currentGrade.label} (자가 신고) · ${applicant.gender.label}',
        style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
      ),
      const SizedBox(height: AppSpace.lg),
      Container(
        padding: const EdgeInsets.all(AppSpace.md),
        decoration: BoxDecoration(
          color: AppColors.surface,
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Count('참여', applicant.participationCount),
            _Count('노쇼', applicant.noShowCount),
            _Count('나와 함께', applicant.playedTogetherCount),
          ],
        ),
      ),
      if (applicant.firstTime) ...[
        const SizedBox(height: AppSpace.sm),
        const Align(alignment: Alignment.centerLeft, child: AppTag('첫 참여')),
      ],
    ],
  );
}

class _Count extends StatelessWidget {
  const _Count(this.label, this.count);

  final String label;
  final int count;

  @override
  Widget build(BuildContext context) => Expanded(
    child: Semantics(
      label: '$label $count회',
      excludeSemantics: true,
      child: Column(
        children: [
          Text('$count', style: AppText.title),
          Text(label, style: AppText.bodySmall, textAlign: TextAlign.center),
        ],
      ),
    ),
  );
}
