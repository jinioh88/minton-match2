import 'package:flutter_test/flutter_test.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:minton_match/core/korea_time.dart';
import 'package:minton_match/core/reference/reference_data.dart';
import 'package:minton_match/features/meetup/meetup.dart';
import 'package:minton_match/features/meetup/meetup_draft.dart';
import 'package:minton_match/features/meetup/meetup_filter.dart';

import '../../support/fake_api.dart';

const _area = Area(code: '11380', name: '은평구', sido: '서울특별시');
final _now = toKorea(testNow);
final _today = dayOf(_now);

MeetupDraft _draft() => MeetupDraft()
  ..pickDay(DateTime.utc(2026, 12, 31), _now)
  ..pickStart(22 * 60)
  ..place = ' 한빛체육관 '
  ..slots = [
    SlotDraft()
      ..high = Grade.b
      ..low = Grade.c
      ..capacity = 4,
  ];

void main() {
  test('시각은 한국 시간으로 보이고 자정을 넘기면 다음 날로 적는다', () {
    expect(Meetup.fromJson(meetupJson()).period, '목 12/31 14:00~17:00');
    final late = Meetup.fromJson(
      meetupJson({
        'startAt': '2026-12-31T14:00:00Z',
        'endAt': '2026-12-31T16:30:00Z',
      }),
    );
    expect(late.period, '목 12/31 23:00~다음 날 01:30');
    // UTC로는 전날이지만 한국은 이미 새해다.
    expect(
      apiDate(dayOf(toKorea(DateTime.utc(2026, 12, 31, 15)))),
      '2027-01-01',
    );
  });

  test('참가비 0원과 적지 않은 것을 구분한다', () {
    expect(feeLabel(0), '무료');
    expect(feeLabel(null), '참가비 미입력');
    expect(feeLabel(500), '500원');
    expect(feeLabel(100000), '100,000원');
  });

  test('급수는 높은 것부터 담는다', () {
    final meetup = Meetup.fromJson(meetupJson());
    expect(meetup.slots.map((slot) => slot.label), ['B~C', 'D~초심']);
    expect(meetup.composition.map((item) => item.grade), [
      Grade.b,
      Grade.c,
      Grade.d,
    ]);
  });

  test('모르는 상태나 이유가 와도 읽는다', () {
    final detail = MeetupDetail.fromJson(
      detailJson({
        'status': 'HIDDEN',
        'myEligibility': {'applicable': false, 'reason': 'BLOCKED'},
      }),
    );
    expect(detail.meetup.status, MeetupStatus.closed);
    expect(detail.reason, IneligibleReason.unknown);
  });

  test('이번 주말은 다가오는 토요일과 일요일이다', () {
    const filter = MeetupFilter(date: DateChoice.weekend);
    (String, String) range(DateTime today) {
      final (from, to) = filter.dateRange(today)!;
      return (apiDate(from), apiDate(to));
    }

    expect(range(_today), ('2027-01-02', '2027-01-03'));
    expect(range(DateTime.utc(2027, 1, 2)), ('2027-01-02', '2027-01-03'));
    expect(range(DateTime.utc(2027, 1, 3)), ('2027-01-03', '2027-01-03'));
    expect(range(DateTime.utc(2027, 1, 4)), ('2027-01-09', '2027-01-10'));
  });

  test('내 급수만과 급수 조건은 함께 켜지지 않는다', () {
    final mine = const MeetupFilter().withOnlyForMe(true);
    final byGrade = mine.withDetails(
      grades: {Grade.c},
      type: null,
      beginnerWelcome: false,
    );
    expect(byGrade.onlyForMe, isFalse);
    expect(byGrade.withOnlyForMe(true).grades, isEmpty);
    expect(
      mine
          .withDetails(
            grades: {},
            type: MeetupType.personal,
            beginnerWelcome: false,
          )
          .onlyForMe,
      isTrue,
    );
  });

  test('오늘이면 지난 시각은 고를 수 없다', () {
    final draft = MeetupDraft();
    expect(draft.startOptions(_now), hasLength(48));
    draft
      ..pickStart(11 * 60)
      ..pickDay(_today, _now);
    expect(draft.start, isNull);
    expect(draft.startOptions(_now).first, 12 * 60 + 30);
  });

  test('종료는 시작 30분 뒤부터 12시간 뒤까지다', () {
    final draft = MeetupDraft()..pickStart(22 * 60);
    expect(minuteLabel(draft.end!), '다음 날 01:00');
    expect(minuteLabel(draft.endOptions.first), '22:30');
    expect(minuteLabel(draft.endOptions.last), '다음 날 10:00');
    expect(draft.endOptions, hasLength(24));
  });

  test('구간이 겹치거나 순서가 뒤집히면 알린다', () {
    final first = SlotDraft()
      ..high = Grade.b
      ..low = Grade.c;
    final second = SlotDraft();
    final draft = MeetupDraft()..slots = [first, second];
    expect(draft.slotError(), isNull);
    expect(draft.slotError(strict: true), contains('골라 주세요'));
    second
      ..high = Grade.c
      ..low = Grade.beginner;
    expect(draft.slotError(), contains('C 급수가 두 구간에'));
    second.high = Grade.d;
    expect(draft.slotError(strict: true), isNull);
    second.low = Grade.a;
    expect(draft.slotError(), contains('더 높은 급수'));
  });

  test('선택 항목을 비우면 보내지 않는다', () {
    expect(_draft().toJson(_area), {
      'type': 'PERSONAL',
      'startAt': '2026-12-31T13:00:00Z',
      'endAt': '2026-12-31T16:00:00Z',
      'areaCode': '11380',
      'placeName': '한빛체육관',
      'slots': [
        {'minSkillLevel': 'C', 'maxSkillLevel': 'B', 'capacity': 4},
      ],
    });
  });

  test('고른 선택 항목을 명세대로 보낸다', () {
    final draft = _draft()
      ..reserved[Grade.a] = 2
      ..reserved[Grade.beginner] = 0
      ..gender = GenderCondition.femaleOnly
      ..matchTypes.add(MatchType.singles)
      ..free = true
      ..description = ' 반가워요 ';
    expect(draft.toJson(_area), containsPair('feeWon', 0));
    expect(
      draft.toJson(_area),
      allOf(
        containsPair('reservedMembers', [
          {'skillLevel': 'A', 'count': 2},
        ]),
        containsPair('genderCondition', 'FEMALE_ONLY'),
        containsPair('matchTypes', ['SINGLES']),
        containsPair('description', '반가워요'),
      ),
    );
  });

  test('미리보기에 내 급수와 확보한 사람이 함께 들어간다', () {
    final draft = _draft()
      ..reserved[Grade.c] = 2
      ..slots.add(
        SlotDraft()
          ..high = Grade.beginner
          ..low = Grade.beginner
          ..capacity = 3,
      );
    final preview = draft.preview(area: _area, myGrade: Grade.c);
    expect(preview.composition, [(grade: Grade.c, count: 3)]);
    expect(preview.beginnerSeatsLeft, 3);
    expect(preview.forMe, isFalse);
  });
}
