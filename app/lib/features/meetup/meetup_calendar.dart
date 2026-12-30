import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../core/korea_time.dart';
import 'meetup.dart';

/// 오늘부터 60일 뒤까지 고르는 달력. 날짜는 모두 한국 날짜([dayOf])다.
class MeetupCalendar extends StatefulWidget {
  const MeetupCalendar({
    required this.today,
    required this.selected,
    required this.onSelected,
    this.counts = const {},
    super.key,
  });

  final DateTime today;
  final DateTime? selected;
  final ValueChanged<DateTime> onSelected;

  /// 날짜마다 모임이 몇 개인지. 있는 날에 점을 찍는다.
  final Map<DateTime, int> counts;

  @override
  State<MeetupCalendar> createState() => _MeetupCalendarState();
}

class _MeetupCalendarState extends State<MeetupCalendar> {
  static const _week = ['일', '월', '화', '수', '목', '금', '토'];

  late DateTime _month = _firstOf(widget.selected ?? widget.today);

  DateTime get _last => widget.today.add(const Duration(days: maxMeetupDays));

  static DateTime _firstOf(DateTime day) => DateTime.utc(day.year, day.month);

  @override
  Widget build(BuildContext context) {
    final next = DateTime.utc(_month.year, _month.month + 1);
    final previous = DateTime.utc(_month.year, _month.month - 1);
    final length = next.difference(_month).inDays;
    // 일요일이 첫 칸이다.
    final offset = _month.weekday % 7;
    final cells = [
      for (var i = 0; i < offset; i++) null,
      for (var i = 0; i < length; i++) _month.add(Duration(days: i)),
    ];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            IconButton(
              tooltip: '이전 달',
              icon: const Icon(Icons.chevron_left),
              onPressed: previous.isBefore(_firstOf(widget.today))
                  ? null
                  : () => setState(() => _month = previous),
            ),
            Expanded(
              child: Semantics(
                liveRegion: true,
                child: Text(
                  '${_month.year}년 ${_month.month}월',
                  style: AppText.cardTitle,
                  textAlign: TextAlign.center,
                ),
              ),
            ),
            IconButton(
              tooltip: '다음 달',
              icon: const Icon(Icons.chevron_right),
              onPressed: next.isAfter(_last)
                  ? null
                  : () => setState(() => _month = next),
            ),
          ],
        ),
        ExcludeSemantics(
          child: Row(
            children: [
              for (final day in _week)
                Expanded(
                  child: _Fit(
                    Text(
                      day,
                      style: AppText.bodySmall.copyWith(
                        color: AppColors.textSecondary,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
        const SizedBox(height: AppSpace.xs),
        for (var row = 0; row < cells.length; row += 7)
          Row(
            children: [
              for (var i = row; i < row + 7; i++)
                Expanded(
                  child: i < cells.length && cells[i] != null
                      ? _day(cells[i]!)
                      : const SizedBox(),
                ),
            ],
          ),
      ],
    );
  }

  Widget _day(DateTime day) {
    final enabled = !day.isBefore(widget.today) && !day.isAfter(_last);
    final selected = day == widget.selected;
    final count = widget.counts[day] ?? 0;
    final radius = BorderRadius.circular(AppRadius.md);
    return Semantics(
      label:
          '${day.month}월 ${day.day}일 ${weekdayLabel(day)}요일'
          '${count > 0 ? ', 모임 $count개' : ''}',
      button: true,
      enabled: enabled,
      selected: selected,
      onTap: enabled ? () => widget.onSelected(day) : null,
      excludeSemantics: true,
      child: Material(
        color: selected ? AppColors.brand : AppColors.background,
        borderRadius: radius,
        child: InkWell(
          onTap: enabled ? () => widget.onSelected(day) : null,
          borderRadius: radius,
          child: SizedBox(
            height: AppSize.input,
            child: Stack(
              alignment: Alignment.center,
              children: [
                _Fit(
                  Text(
                    '${day.day}',
                    style: AppText.button.copyWith(
                      fontWeight: enabled ? null : AppText.body.fontWeight,
                      color: !enabled
                          ? AppColors.disabledText
                          : selected
                          ? AppColors.textOnBrand
                          : AppColors.text,
                    ),
                  ),
                ),
                if (count > 0)
                  Positioned(
                    bottom: AppSpace.xs,
                    child: DecoratedBox(
                      decoration: BoxDecoration(
                        color: selected
                            ? AppColors.textOnBrand
                            : AppColors.brandStrong,
                        shape: BoxShape.circle,
                      ),
                      child: const SizedBox.square(dimension: AppSpace.xs),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// 칸의 크기가 정해져 있어 글자를 키워도 칸 안에 맞춘다.
class _Fit extends StatelessWidget {
  const _Fit(this.child);

  final Widget child;

  @override
  Widget build(BuildContext context) =>
      FittedBox(fit: BoxFit.scaleDown, child: child);
}
