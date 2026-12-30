import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../core/auth/session.dart';
import '../../core/reference/reference_data.dart';
import 'meetup.dart';

enum DateChoice { today, tomorrow, weekend, day }

/// 찾기의 조건.
@immutable
class MeetupFilter {
  const MeetupFilter({
    this.date,
    this.day,
    this.areaCodes = const {},
    this.grades = const {},
    this.type,
    this.beginnerWelcome = false,
    this.onlyForMe = false,
  });

  final DateChoice? date;

  /// [DateChoice.day]일 때 고른 날.
  final DateTime? day;
  final Set<String> areaCodes;
  final Set<Grade> grades;
  final MeetupType? type;
  final bool beginnerWelcome;
  final bool onlyForMe;

  bool get isEmpty => this == const MeetupFilter();

  /// `조건` 창에서 고른 것의 수.
  int get detailCount =>
      (grades.isEmpty ? 0 : 1) +
      (type == null ? 0 : 1) +
      (beginnerWelcome ? 1 : 0);

  MeetupFilter withDate(DateChoice? date, [DateTime? day]) =>
      _copy(date: () => date, day: () => day);

  MeetupFilter withAreas(Set<String> codes) => _copy(areaCodes: codes);

  /// 급수를 고르면 `내 급수만`은 꺼진다.
  MeetupFilter withDetails({
    required Set<Grade> grades,
    required MeetupType? type,
    required bool beginnerWelcome,
  }) => _copy(
    grades: grades,
    type: () => type,
    beginnerWelcome: beginnerWelcome,
    onlyForMe: grades.isEmpty && onlyForMe,
  );

  /// `내 급수만`을 켜면 고른 급수는 지운다.
  MeetupFilter withOnlyForMe(bool value) =>
      _copy(onlyForMe: value, grades: value ? const {} : grades);

  MeetupFilter _copy({
    DateChoice? Function()? date,
    DateTime? Function()? day,
    Set<String>? areaCodes,
    Set<Grade>? grades,
    MeetupType? Function()? type,
    bool? beginnerWelcome,
    bool? onlyForMe,
  }) => MeetupFilter(
    date: date == null ? this.date : date(),
    day: day == null ? this.day : day(),
    areaCodes: areaCodes ?? this.areaCodes,
    grades: grades ?? this.grades,
    type: type == null ? this.type : type(),
    beginnerWelcome: beginnerWelcome ?? this.beginnerWelcome,
    onlyForMe: onlyForMe ?? this.onlyForMe,
  );

  /// 고른 날짜의 처음과 끝. [today]는 한국의 오늘이다.
  (DateTime, DateTime)? dateRange(DateTime today) {
    switch (date) {
      case null:
        return null;
      case DateChoice.today:
        return (today, today);
      case DateChoice.tomorrow:
        final tomorrow = today.add(const Duration(days: 1));
        return (tomorrow, tomorrow);
      case DateChoice.weekend:
        final sunday = today.add(
          Duration(days: DateTime.sunday - today.weekday),
        );
        final saturday = sunday.subtract(const Duration(days: 1));
        return (today.isAfter(saturday) ? today : saturday, sunday);
      case DateChoice.day:
        return (day!, day!);
    }
  }

  /// 날짜를 뺀 조건. 목록과 달력이 함께 쓴다.
  Map<String, dynamic> toQuery() => {
    if (areaCodes.isNotEmpty) 'areaCodes': areaCodes.toList(),
    if (grades.isNotEmpty)
      'skillLevels': [for (final grade in grades) grade.apiName],
    if (type case final type?) 'type': type.apiName,
    if (beginnerWelcome) 'beginnerWelcome': true,
    if (onlyForMe) 'onlyForMe': true,
  };

  @override
  bool operator ==(Object other) =>
      other is MeetupFilter &&
      other.date == date &&
      other.day == day &&
      setEquals(other.areaCodes, areaCodes) &&
      setEquals(other.grades, grades) &&
      other.type == type &&
      other.beginnerWelcome == beginnerWelcome &&
      other.onlyForMe == onlyForMe;

  @override
  int get hashCode => Object.hash(
    date,
    day,
    Object.hashAllUnordered(areaCodes),
    Object.hashAllUnordered(grades),
    type,
    beginnerWelcome,
    onlyForMe,
  );
}

/// 고른 조건. 앱을 켜 둔 동안만 기억한다.
final chosenFilterProvider = NotifierProvider<ChosenFilter, MeetupFilter>(
  ChosenFilter.new,
);

class ChosenFilter extends Notifier<MeetupFilter> {
  @override
  MeetupFilter build() => const MeetupFilter();

  void set(MeetupFilter filter) => state = filter;
}

/// 실제로 쓰는 조건. `내 급수만`은 회원에게만 쓸 수 있다.
final meetupFilterProvider = Provider<MeetupFilter>((ref) {
  final filter = ref.watch(chosenFilterProvider);
  return ref.watch(sessionStatusProvider) == SessionStatus.member
      ? filter
      : filter.withOnlyForMe(false);
});
