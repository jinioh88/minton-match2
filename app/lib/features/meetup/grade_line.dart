import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/grade_badge.dart';
import 'meetup.dart';

/// 모인 사람과 빈자리. 높은 급수부터 놓고, 내가 갈 수 있는 빈자리만 노란색이다.
class GradeLine extends StatelessWidget {
  const GradeLine({required this.composition, required this.slots, super.key});

  /// 하나씩 그리는 한도. 넘으면 급수별로 묶는다.
  static const maxSingles = 14;

  final List<GradeCount> composition;
  final List<MeetupSlot> slots;

  @override
  Widget build(BuildContext context) {
    final vacancies = slots.fold(0, (sum, slot) => sum + slot.seatsLeft);
    final people = composition.fold(0, (sum, item) => sum + item.count);
    final grouped = people + vacancies > maxSingles;

    Iterable<Widget> repeat(int count, Widget badge) => grouped
        ? [if (count > 0) _Counted(badge: badge, count: count)]
        : [for (var i = 0; i < count; i++) badge];

    return Semantics(
      label: [
        for (final item in composition) '${item.grade.label} ${item.count}명',
        if (vacancies > 0) '빈자리 $vacancies개',
      ].join(', '),
      excludeSemantics: true,
      child: Wrap(
        spacing: grouped ? AppSpace.md : AppSpace.xs,
        runSpacing: AppSpace.xs,
        children: [
          for (final item in composition)
            ...repeat(item.count, GradeBadge(item.grade)),
          for (final slot in slots)
            ...repeat(slot.seatsLeft, VacancyBadge(mine: slot.forMe)),
        ],
      ),
    );
  }
}

class _Counted extends StatelessWidget {
  const _Counted({required this.badge, required this.count});

  final Widget badge;
  final int count;

  @override
  Widget build(BuildContext context) => Row(
    mainAxisSize: MainAxisSize.min,
    children: [
      badge,
      const SizedBox(width: AppSpace.xs),
      Text('×$count', style: AppText.button),
    ],
  );
}

/// 점선으로 그린 빈자리.
class VacancyBadge extends StatelessWidget {
  const VacancyBadge({required this.mine, super.key});

  final bool mine;

  @override
  Widget build(BuildContext context) => CustomPaint(
    painter: _DashedCircle(
      fill: mine ? AppColors.highlight : AppColors.background,
      stroke: mine ? AppColors.text : AppColors.control,
    ),
    child: SizedBox.square(
      dimension: AppSize.grade,
      child: Icon(
        Icons.add,
        size: AppSpace.lg,
        color: mine ? AppColors.text : AppColors.control,
      ),
    ),
  );
}

class _DashedCircle extends CustomPainter {
  const _DashedCircle({required this.fill, required this.stroke});

  static const _dashes = 12;
  static const _strokeWidth = 1.5;

  final Color fill;
  final Color stroke;

  @override
  void paint(Canvas canvas, Size size) {
    final circle = (Offset.zero & size).deflate(_strokeWidth / 2);
    canvas.drawOval(circle, Paint()..color = fill);
    final line = Paint()
      ..color = stroke
      ..style = PaintingStyle.stroke
      ..strokeWidth = _strokeWidth;
    const step = 2 * math.pi / _dashes;
    for (var i = 0; i < _dashes; i++) {
      canvas.drawArc(circle, i * step, step * 0.6, false, line);
    }
  }

  @override
  bool shouldRepaint(_DashedCircle old) =>
      old.fill != fill || old.stroke != stroke;
}
