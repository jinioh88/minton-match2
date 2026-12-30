import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/app_chip.dart';
import '../../components/area_chips.dart';
import '../../core/auth/session.dart';
import '../../core/korea_time.dart';
import '../../core/reference/reference_data.dart';
import '../meetup/meetup.dart';
import '../meetup/meetup_calendar.dart';
import '../meetup/meetup_filter.dart';
import '../meetup/meetup_repository.dart';
import '../profile/profile_repository.dart';

/// 찾기의 조건 두 줄. 고르면 바로 목록에 반영한다.
class FilterBar extends ConsumerWidget {
  const FilterBar({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final filter = ref.watch(meetupFilterProvider);
    final myGrade = ref.watch(sessionStatusProvider) == SessionStatus.member
        ? ref.watch(myProfileProvider).value?.grade
        : null;
    final day = filter.day;

    void apply(MeetupFilter next) =>
        ref.read(chosenFilterProvider.notifier).set(next);
    Widget dateChip(DateChoice choice, String label) => AppChip(
      label: label,
      selected: filter.date == choice,
      onTap: () =>
          apply(filter.withDate(filter.date == choice ? null : choice)),
    );

    return Column(
      children: [
        _ChipRow(
          children: [
            AppChip(
              label: day == null
                  ? '날짜 선택'
                  : '${shortDate(day)} (${weekdayLabel(day)})',
              selected: day != null,
              opensSheet: true,
              onTap: () => _pickDay(context, ref, filter),
            ),
            dateChip(DateChoice.today, '오늘'),
            dateChip(DateChoice.tomorrow, '내일'),
            dateChip(DateChoice.weekend, '이번 주말'),
          ],
        ),
        const SizedBox(height: AppSpace.sm),
        _ChipRow(
          children: [
            AppChip(
              label: _areaLabel(ref, filter.areaCodes),
              selected: filter.areaCodes.isNotEmpty,
              opensSheet: true,
              onTap: () => _pickAreas(context, ref, filter),
            ),
            if (myGrade != null)
              AppChip(
                label: '내 급수(${myGrade.label})만',
                selected: filter.onlyForMe,
                onTap: () => apply(filter.withOnlyForMe(!filter.onlyForMe)),
              ),
            AppChip(
              label: filter.detailCount == 0
                  ? '조건'
                  : '조건 ${filter.detailCount}',
              selected: filter.detailCount > 0,
              opensSheet: true,
              onTap: () => _pickDetails(context, ref, filter),
            ),
          ],
        ),
        const SizedBox(height: AppSpace.sm),
      ],
    );
  }

  String _areaLabel(WidgetRef ref, Set<String> codes) {
    if (codes.isEmpty) return '동네 선택';
    final areas = ref.watch(areasProvider).value ?? const <Area>[];
    final first = areas.where((area) => codes.contains(area.code)).firstOrNull;
    if (first == null) return '동네 ${codes.length}곳';
    return codes.length == 1
        ? first.name
        : '${first.name} 외 ${codes.length - 1}곳';
  }

  Future<void> _pickDay(
    BuildContext context,
    WidgetRef ref,
    MeetupFilter filter,
  ) async {
    final today = dayOf(toKorea(ref.read(clockProvider)()));
    final next = await showAppBottomSheet<MeetupFilter>(
      context,
      title: '날짜 선택',
      builder: (context) => Consumer(
        builder: (context, ref, _) {
          final days = ref.watch(meetupDaysProvider);
          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              MeetupCalendar(
                today: today,
                selected: filter.day,
                counts: days.value ?? const {},
                onSelected: (day) => Navigator.pop(
                  context,
                  // 오늘과 내일은 버튼으로도 고를 수 있어 같은 것으로 본다.
                  switch (day.difference(today).inDays) {
                    0 => filter.withDate(DateChoice.today),
                    1 => filter.withDate(DateChoice.tomorrow),
                    _ => filter.withDate(DateChoice.day, day),
                  },
                ),
              ),
              const SizedBox(height: AppSpace.md),
              Text(
                days.hasError
                    ? '모임이 있는 날을 불러오지 못했어요. 날짜는 고를 수 있어요.'
                    : '점이 있는 날에 모임이 있어요.',
                style: AppText.bodySmall.copyWith(
                  color: AppColors.textSecondary,
                ),
              ),
            ],
          );
        },
      ),
      footerBuilder: (context) => AppButton(
        label: '모든 날짜 보기',
        kind: AppButtonKind.secondary,
        onPressed: () => Navigator.pop(context, filter.withDate(null)),
      ),
    );
    if (next != null) ref.read(chosenFilterProvider.notifier).set(next);
  }

  Future<void> _pickAreas(
    BuildContext context,
    WidgetRef ref,
    MeetupFilter filter,
  ) async {
    var draft = filter.areaCodes;
    final codes = await showAppBottomSheet<Set<String>>(
      context,
      title: '어느 동네를 볼까요?',
      builder: (context) => StatefulBuilder(
        builder: (context, setSheetState) => AreaChips(
          selected: draft,
          onTap: (area) =>
              setSheetState(() => draft = _toggled(draft, area.code)),
        ),
      ),
      footerBuilder: (context) => _SheetButtons(
        clearLabel: '모든 동네',
        onClear: () => Navigator.pop(context, const <String>{}),
        onApply: () => Navigator.pop(context, draft),
      ),
    );
    if (codes != null) {
      ref.read(chosenFilterProvider.notifier).set(filter.withAreas(codes));
    }
  }

  Future<void> _pickDetails(
    BuildContext context,
    WidgetRef ref,
    MeetupFilter filter,
  ) async {
    var (grades, type, beginner) = (
      filter.grades,
      filter.type,
      filter.beginnerWelcome,
    );
    final next = await showAppBottomSheet<MeetupFilter>(
      context,
      title: '어떤 모임을 볼까요?',
      builder: (context) => StatefulBuilder(
        builder: (context, setSheetState) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Section('급수', [
              for (final grade in Grade.values.reversed)
                AppChip(
                  label: grade.label,
                  selected: grades.contains(grade),
                  onTap: () =>
                      setSheetState(() => grades = _toggled(grades, grade)),
                ),
            ]),
            _Section('유형', [
              for (final value in MeetupType.values)
                AppChip(
                  label: value.label,
                  selected: type == value,
                  onTap: () =>
                      setSheetState(() => type = type == value ? null : value),
                ),
            ]),
            _Section('초심 자리가 남은 모임', [
              AppChip(
                label: '초보 환영',
                selected: beginner,
                onTap: () => setSheetState(() => beginner = !beginner),
              ),
            ]),
          ],
        ),
      ),
      footerBuilder: (context) => _SheetButtons(
        clearLabel: '조건 지우기',
        onClear: () => Navigator.pop(
          context,
          filter.withDetails(
            grades: const {},
            type: null,
            beginnerWelcome: false,
          ),
        ),
        onApply: () => Navigator.pop(
          context,
          filter.withDetails(
            grades: grades,
            type: type,
            beginnerWelcome: beginner,
          ),
        ),
      ),
    );
    if (next != null) ref.read(chosenFilterProvider.notifier).set(next);
  }
}

Set<T> _toggled<T>(Set<T> values, T value) =>
    values.contains(value) ? values.difference({value}) : {...values, value};

/// 넘치면 옆으로 미는 한 줄.
class _ChipRow extends StatelessWidget {
  const _ChipRow({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => SizedBox(
    width: double.infinity,
    child: SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      padding: const EdgeInsets.symmetric(horizontal: AppSpace.xl),
      child: Row(
        children: [
          for (final (index, child) in children.indexed) ...[
            if (index > 0) const SizedBox(width: AppSpace.sm),
            child,
          ],
        ],
      ),
    ),
  );
}

class _Section extends StatelessWidget {
  const _Section(this.title, this.chips);

  final String title;
  final List<Widget> chips;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: AppSpace.xl),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(title, style: AppText.section),
        const SizedBox(height: AppSpace.sm),
        Wrap(spacing: AppSpace.sm, runSpacing: AppSpace.sm, children: chips),
      ],
    ),
  );
}

class _SheetButtons extends StatelessWidget {
  const _SheetButtons({
    required this.clearLabel,
    required this.onClear,
    required this.onApply,
  });

  final String clearLabel;
  final VoidCallback onClear;
  final VoidCallback onApply;

  @override
  Widget build(BuildContext context) => Row(
    children: [
      Expanded(
        child: AppButton(
          label: clearLabel,
          kind: AppButtonKind.secondary,
          onPressed: onClear,
        ),
      ),
      const SizedBox(width: AppSpace.sm),
      Expanded(
        child: AppButton(label: '모임 보기', onPressed: onApply),
      ),
    ],
  );
}
