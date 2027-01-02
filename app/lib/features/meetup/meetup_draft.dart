import 'dart:convert';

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

/// 고치고 있는 글. 로그인이 풀려도 같은 회원이 돌아오면 이어서 고친다.
/// 나가거나 저장한 것은 [MeetupDraft.closed]로 표시해 다시 쓰지 않는다.
final meetupEditProvider = NotifierProvider<MeetupEdit, MeetupDraft?>(
  MeetupEdit.new,
);

class MeetupEdit extends Notifier<MeetupDraft?> {
  @override
  MeetupDraft? build() => null;

  void start(MeetupDetail detail, {required int memberId}) =>
      state = MeetupDraft.edit(detail, memberId: memberId);

  void clear() => state = null;
}

/// 고치기 시작할 때의 글. 바뀐 것을 가려낼 때 견준다.
class MeetupOriginal {
  MeetupOriginal(this.detail, {required this.memberId});

  final MeetupDetail detail;

  /// 고치는 회원. 다른 회원에게는 이 내용을 보여주지 않는다.
  final int memberId;

  late final Map<String, dynamic> _content;

  int get id => detail.meetup.id!;
  int get version => detail.version;
  int get applicants => detail.pendingCount ?? 0;
  int get participants => detail.meetup.slots.fold(
    0,
    (sum, slot) => sum + slot.capacity - slot.seatsLeft,
  );
}

class SlotDraft {
  SlotDraft();

  SlotDraft.of(MeetupSlot slot)
    : id = slot.id,
      high = slot.high,
      low = slot.low,
      capacity = slot.capacity,
      taken = slot.capacity - slot.seatsLeft;

  /// 이미 올린 구간의 번호. 새로 더한 구간이면 `null`이다.
  int? id;
  Grade? high;
  Grade? low;
  int capacity = 1;

  /// 이미 승인한 사람 수. 이보다 줄이거나 지울 수 없다.
  int taken = 0;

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
  MeetupDraft();

  /// 올린 글을 고친다.
  MeetupDraft.edit(MeetupDetail detail, {required int memberId}) {
    final meetup = detail.meetup;
    type = meetup.type;
    day = dayOf(meetup.start);
    start = meetup.start.difference(day!).inMinutes;
    end = meetup.end.difference(day!).inMinutes;
    area = meetup.area;
    place = meetup.placeName;
    slots = [for (final slot in meetup.slots) SlotDraft.of(slot)];
    for (final item in detail.reserved) {
      reserved[item.grade] = item.count;
    }
    gender = meetup.gender;
    matchTypes.addAll(meetup.matchTypes);
    free = meetup.feeWon == 0;
    fee = switch (meetup.feeWon) {
      null || 0 => '',
      final won => '$won',
    };
    description = detail.description ?? '';
    original = MeetupOriginal(detail, memberId: memberId).._content = _content;
  }

  /// 올린 글을 고치는 중이면 그 글이다.
  MeetupOriginal? original;

  /// 저장했거나 그만두었다. 나가는 동안 화면이 비지 않도록 내용은 남겨 둔다.
  bool closed = false;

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

  /// 고치는 글이면 모임의 길이를 그대로 둔다.
  void pickStart(int minute) {
    final length = original != null && start != null && end != null
        ? end! - start!
        : _defaultLength;
    start = minute;
    end = minute + length;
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

  /// 견줄 수 있게 모든 항목을 담은 내용. 아직 다 고르지 않았어도 만들 수 있다.
  Map<String, dynamic> get _content => {
    'type': type.apiName,
    'startAt': day == null || start == null ? null : apiInstant(_at(start!)),
    'endAt': day == null || end == null ? null : apiInstant(_at(end!)),
    'areaCode': area?.code,
    'placeName': place.trim(),
    'slots': [
      for (final slot in slots)
        {
          'slotId': ?slot.id,
          'minSkillLevel': slot.low?.apiName,
          'maxSkillLevel': slot.high?.apiName,
          'capacity': slot.capacity,
        },
    ],
    'reservedMembers': [
      for (final grade in Grade.values)
        if (reserved[grade] case final count? when count > 0)
          {'skillLevel': grade.apiName, 'count': count},
    ],
    'genderCondition': gender.apiName,
    'matchTypes': [
      for (final type in MatchType.values)
        if (matchTypes.contains(type)) type.apiName,
    ],
    'feeWon': feeWon,
    'description': description.trim().isEmpty ? null : description.trim(),
  };

  /// 서버에 보낼 항목. 답을 놓친 적이 있으면 지금 서버의 글이 처음 읽은 글과 다를 수 있어
  /// 바꾼 것이 없어 보여도 모두 보낸다. 다르면 서버가 판이 어긋났다고 알려 준다.
  Map<String, dynamic> get update => unconfirmed == null ? changes : _content;

  /// 고치기 시작할 때와 달라진 항목. 비운 참가비와 한마디는 `null`로 담아야 지워진다.
  Map<String, dynamic> get changes {
    final before = original!._content;
    return {
      for (final MapEntry(:key, :value) in _content.entries)
        if (jsonEncode(value) != jsonEncode(before[key])) key: value,
    };
  }

  /// 올린 뒤에 보일 카드. 주최자의 급수가 모인 사람에 들어간다.
  Meetup preview({required Area area, required Grade myGrade}) {
    final counts = {for (final item in _reserved) item.grade: item.count};
    void add(Grade grade, int count) =>
        counts[grade] = (counts[grade] ?? 0) + count;
    if (original case final original?) {
      // 지금 모인 사람에서 확보한 인원만 새로 적은 수로 바꾼다.
      for (final item in original.detail.meetup.composition) {
        add(item.grade, item.count);
      }
      for (final item in original.detail.reserved) {
        add(item.grade, -item.count);
      }
      counts.removeWhere((_, count) => count <= 0);
    } else {
      add(myGrade, 1);
    }
    final slotViews = [
      for (final slot in slots)
        MeetupSlot(
          high: slot.high!,
          low: slot.low!,
          capacity: slot.capacity,
          seatsLeft: slot.capacity - slot.taken,
        ),
    ]..sort((a, b) => b.high.order - a.high.order);
    return Meetup(
      type: type,
      status: original?.detail.meetup.status ?? MeetupStatus.open,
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
