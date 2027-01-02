import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../core/korea_time.dart';
import 'meetup.dart';
import 'participation.dart';

/// 신청한 뒤 바뀐 것을 신청할 때와 지금으로 나란히 보여준다.
class ChangeBox extends StatelessWidget {
  const ChangeBox({required this.changes, required this.meetup, super.key});

  final MeetupChanges changes;
  final Meetup meetup;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.all(AppSpace.lg),
    decoration: BoxDecoration(
      border: Border.all(color: AppColors.control),
      borderRadius: BorderRadius.circular(AppRadius.lg),
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: const Text('신청한 뒤 바뀌었어요', style: AppText.cardTitle),
        ),
        if (changes.schedule)
          _Item('일시', periodLabel(changes.start, changes.end), meetup.period),
        if (changes.place) _Item('장소', changes.location, meetup.location),
        if (changes.fee) _Item('참가비', feeLabel(changes.feeWon), meetup.fee),
      ],
    ),
  );
}

class _Item extends StatelessWidget {
  const _Item(this.name, this.before, this.now);

  final String name;
  final String before;
  final String now;

  @override
  Widget build(BuildContext context) => Semantics(
    label: '$name, 전 $before, 지금 $now',
    excludeSemantics: true,
    child: Padding(
      padding: const EdgeInsets.only(top: AppSpace.sm),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            name,
            style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
          ),
          Text(
            '전  $before',
            style: AppText.body.copyWith(color: AppColors.textSecondary),
          ),
          Text(
            '지금  $now',
            style: AppText.body.copyWith(fontWeight: FontWeight.w700),
          ),
        ],
      ),
    ),
  );
}
