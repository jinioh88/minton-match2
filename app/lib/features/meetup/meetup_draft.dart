import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../core/korea_time.dart';
import '../../core/reference/reference_data.dart';
import 'meetup.dart';

const maxSlots = 6;
const maxSlotCapacity = 20;
const maxReserved = 30;
const minPlaceLength = 2;
const maxPlaceLength = 30;
const maxDescriptionLength = 500;
const maxFeeWon = 100000;

/// 시각을 고르는 단위와 모임의 최대 길이(분).
const timeStep = 30;
const _dayMinutes = 24 * 60;
const _maxLength = 12 * 60;
const _defaultLength = 3 * 60;

/// 적고 있는 모임. 올리거나 나갈 때까지 남아 있어, 로그인이 풀려도 이어서 적는다.
/// 버릴 때는 `ref.invalidate`한다.
final meetupDraftProvider = Provider<MeetupDraft>((ref) => MeetupDraft());

class SlotDraft {
  Grade? high;
  Grade? low;
  int capacity = 1;

  bool get complete => high != null && low != null;
  bool get reversed => complete && high!.order < low!.order;

  Iterable<Grade> get grades => !complete
      ? const []
      : Grade.values.where(
          (grade) => grade.order >= low!.order && grade.order <= high!.order,
        );
}

/// 화면에서 바로 고치는 값.
class MeetupDraft {
  int step = 0;
  MeetupType type = MeetupType.personal;
  DateTime? day;

  /// 고른 날의 0시부터 센 분. [end]는 자정을 넘기면 하루보다 크다.
  int? start;
  int? end;

  /// 고르지 않으면 선호 동네의 첫 번째를 쓴다.
  Area? area;
  String place = '';
  List<SlotDraft> slots = [SlotDraft()];
  final Map<Grade, int> reserved = {};
  GenderCondition gender = GenderCondition.any;
  final Set<MatchType> matchTypes = {};
  bool free = false;
  String fee = '';
  String description = '';

  /// 연결이 끊겨 올라갔는지 모르는 내용.
  String? unconfirmed;

  bool get isEmpty =>
      type == MeetupType.personal &&
      day == null &&
      start == null &&
      area == null &&
      place.isEmpty &&
      slots.length == 1 &&
      slots.single.high == null &&
      slots.single.low == null &&
      slots.single.capacity == 1 &&
      reserved.values.every((count) => count == 0) &&
      gender == GenderCondition.any &&
      matchTypes.isEmpty &&
      !free &&
      fee.isEmpty &&
      description.isEmpty;

  DateTime _at(int minutes) => day!.add(Duration(minutes: minutes));

  int? get feeWon => free ? 0 : int.tryParse(fee);

  /// 오늘이면 지난 시각을 뺀다. [now]는 한국 시간이다.
  List<int> startOptions(DateTime now) {
    final passed = day == dayOf(now) ? now.hour * 60 + now.minute : -1;
    return [
      for (var minute = 0; minute < _dayMinutes; minute += timeStep)
        if (minute > passed) minute,
    ];
  }

  List<int> get endOptions => [
    for (
      var minute = start! + timeStep;
      minute <= start! + _maxLength;
      minute += timeStep
    )
      minute,
  ];

  void pickDay(DateTime picked, DateTime now) {
    day = picked;
    if (start != null && !startOptions(now).contains(start)) {
      start = null;
      end = null;
    }
  }

  void pickStart(int minute) {
    start = minute;
    end = minute + _defaultLength;
  }

  /// 급수를 덜 골랐거나 잘못 골랐으면 이유. 아직 고르는 중인 것은 [strict]일 때만 알린다.
  String? slotError({bool strict = false}) {
    if (slots.any((slot) => slot.reversed)) {
      return '높은 급수에 더 높은 급수를 골라 주세요';
    }
    final seen = <Grade>{};
    for (final slot in slots) {
      for (final grade in slot.grades) {
        if (!seen.add(grade)) {
          return '${grade.label} 급수가 두 구간에 들어 있어요. 겹치지 않게 골라 주세요';
        }
      }
    }
    if (strict && slots.any((slot) => !slot.complete)) {
      return '모집할 급수를 골라 주세요';
    }
    return null;
  }

  /// 첫 단계에서 빠지거나 틀린 것. 장소는 입력창 아래에 따로 알린다.
  String? scheduleError(DateTime now, Area? area) {
    if (day == null) return '날짜를 골라 주세요';
    if (start == null) return '시작 시각을 골라 주세요';
    if (!_at(start!).isAfter(now)) return '시작 시각이 지났어요. 다시 골라 주세요';
    if (area == null) return '지역을 골라 주세요';
    return null;
  }

  String? get placeError {
    final length = place.trim().length;
    return length < minPlaceLength || length > maxPlaceLength
        ? '체육관 이름을 $minPlaceLength~$maxPlaceLength자로 적어 주세요'
        : null;
  }

  String? get feeError =>
      (feeWon ?? 0) > maxFeeWon ? '참가비는 10만 원까지 적을 수 있어요' : null;

  Map<String, dynamic> toJson(Area area) => {
    'type': type.apiName,
    'startAt': apiInstant(_at(start!)),
    'endAt': apiInstant(_at(end!)),
    'areaCode': area.code,
    'placeName': place.trim(),
    'slots': [
      for (final slot in slots)
        {
          'minSkillLevel': slot.low!.apiName,
          'maxSkillLevel': slot.high!.apiName,
          'capacity': slot.capacity,
        },
    ],
    if (_reserved.isNotEmpty)
      'reservedMembers': [
        for (final item in _reserved)
          {'skillLevel': item.grade.apiName, 'count': item.count},
      ],
    if (gender != GenderCondition.any) 'genderCondition': gender.apiName,
    if (matchTypes.isNotEmpty)
      'matchTypes': [for (final type in matchTypes) type.apiName],
    'feeWon': ?feeWon,
    if (description.trim().isNotEmpty) 'description': description.trim(),
  };

  List<GradeCount> get _reserved => [
    for (final MapEntry(:key, :value) in reserved.entries)
      if (value > 0) (grade: key, count: value),
  ];

  /// 올린 뒤에 보일 카드. 주최자의 급수가 모인 사람에 들어간다.
  Meetup preview({required Area area, required Grade myGrade}) {
    final counts = {for (final item in _reserved) item.grade: item.count};
    counts[myGrade] = (counts[myGrade] ?? 0) + 1;
    final slotViews = [
      for (final slot in slots)
        MeetupSlot(
          high: slot.high!,
          low: slot.low!,
          capacity: slot.capacity,
          seatsLeft: slot.capacity,
        ),
    ]..sort((a, b) => b.high.order - a.high.order);
    return Meetup(
      type: type,
      status: MeetupStatus.open,
      start: _at(start!),
      end: _at(end!),
      area: area,
      placeName: place.trim(),
      slots: slotViews,
      composition: [
        for (final grade in Grade.values.reversed)
          if (counts[grade] case final count?) (grade: grade, count: count),
      ],
      beginnerSeatsLeft: [
        for (final slot in slotViews)
          if (slot.low == Grade.beginner) slot.seatsLeft,
      ].fold(0, (sum, seats) => sum + seats),
      gender: gender,
      matchTypes: matchTypes,
      feeWon: feeWon,
    );
  }
}

/// `14:00`, 자정을 넘기면 `다음 날 01:00`.
String minuteLabel(int minute) {
  final time = clockLabel(
    DateTime.utc(2000).add(Duration(minutes: minute % _dayMinutes)),
  );
  return minute >= _dayMinutes ? '다음 날 $time' : time;
}
