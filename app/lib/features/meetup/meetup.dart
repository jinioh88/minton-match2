import 'package:minton_design_tokens/tokens.dart';

import '../../core/korea_time.dart';
import '../../core/reference/reference_data.dart';
import 'participation.dart';

/// 모집 글은 오늘부터 이만큼 뒤까지 올리고 찾는다.
const maxMeetupDays = 60;

enum MeetupType {
  personal('PERSONAL', '개인', '그날 함께 칠 사람을 모아요.'),
  clubGuest('CLUB_GUEST', '모임 게스트', '정기 모임에 게스트를 초대해요.');

  const MeetupType(this.apiName, this.label, this.description);

  final String apiName;
  final String label;
  final String description;
}

enum MeetupStatus {
  open('OPEN'),
  closed('CLOSED'),
  canceled('CANCELED');

  const MeetupStatus(this.apiName);

  final String apiName;
}

enum GenderCondition {
  any('ANY', '무관'),
  femaleOnly('FEMALE_ONLY', '여성만'),
  maleOnly('MALE_ONLY', '남성만');

  const GenderCondition(this.apiName, this.label);

  final String apiName;
  final String label;
}

enum MatchType {
  mensDoubles('MENS_DOUBLES', '남복'),
  womensDoubles('WOMENS_DOUBLES', '여복'),
  mixedDoubles('MIXED_DOUBLES', '혼복'),
  singles('SINGLES', '단식');

  const MatchType(this.apiName, this.label);

  final String apiName;
  final String label;
}

/// 신청할 수 없는 이유.
enum IneligibleReason {
  notLoggedIn('NOT_LOGGED_IN'),
  profileRequired('PROFILE_REQUIRED'),
  host('HOST'),
  noSlotForMyLevel('NO_SLOT_FOR_MY_LEVEL'),
  genderNotMatched('GENDER_NOT_MATCHED'),
  slotFull('SLOT_FULL'),
  notOpen('NOT_OPEN'),

  /// 이 앱이 모르는 값. 서버가 나중에 이유를 더해도 화면이 열려야 한다.
  /// 이미 신청했거나 거절된 것은 이유 대신 내 상태([MyStanding])로 보여주므로 여기에 두지 않는다.
  unknown('');

  const IneligibleReason(this.apiName);

  final String apiName;
}

/// `B~C`처럼 높은 급수를 앞에 쓴다. 한 급수면 하나만 쓴다.
String gradeRangeLabel(Grade high, Grade low) =>
    high == low ? high.label : '${high.label}~${low.label}';

/// 급수 구간 하나.
class MeetupSlot {
  const MeetupSlot({
    required this.high,
    required this.low,
    required this.capacity,
    required this.seatsLeft,
    this.id,
    this.forMe = false,
    this.myLevelInRange = false,
  });

  factory MeetupSlot.fromJson(Map<String, dynamic> json) => MeetupSlot(
    id: json['slotId'] as int,
    high: GradeApi.parse(json['maxSkillLevel'] as String),
    low: GradeApi.parse(json['minSkillLevel'] as String),
    capacity: json['capacity'] as int,
    seatsLeft: json['seatsLeft'] as int,
    forMe: json['forMe'] == true,
    myLevelInRange: json['myLevelInRange'] == true,
  );

  /// 아직 올리지 않은 미리보기에는 없다.
  final int? id;
  final Grade high;
  final Grade low;
  final int capacity;
  final int seatsLeft;

  /// 내가 갈 수 있는 자리가 있는지. 노란색은 이 값으로만 칠한다.
  final bool forMe;

  /// 자리와 성별 조건은 보지 않고 내 급수가 드는지만 본 값.
  final bool myLevelInRange;

  String get label => gradeRangeLabel(high, low);
}

typedef GradeCount = ({Grade grade, int count});

/// 목록의 카드에 보이는 내용. 급수와 구간은 높은 것부터 온다.
class Meetup {
  const Meetup({
    required this.type,
    required this.status,
    required this.start,
    required this.end,
    required this.area,
    required this.placeName,
    required this.slots,
    required this.composition,
    required this.beginnerSeatsLeft,
    required this.gender,
    required this.matchTypes,
    this.id,
    this.feeWon,
    this.forMe = false,
  });

  factory Meetup.fromJson(Map<String, dynamic> json) {
    return Meetup(
      id: json['meetupId'] as int,
      type: MeetupType.values.firstWhere(
        (type) => type.apiName == json['type'],
      ),
      status: MeetupStatus.values.firstWhere(
        (status) => status.apiName == json['status'],
        // 나중에 생길 상태(관리자가 숨김)는 신청할 수 없는 글로 본다.
        orElse: () => MeetupStatus.closed,
      ),
      start: toKorea(DateTime.parse(json['startAt'] as String)),
      end: toKorea(DateTime.parse(json['endAt'] as String)),
      area: Area.fromJson(json['area'] as Map<String, dynamic>),
      placeName: json['placeName'] as String,
      slots: [
        for (final slot in _maps(json['slots'])) MeetupSlot.fromJson(slot),
      ],
      composition: [
        for (final item in _maps(json['composition'])) _gradeCount(item),
      ],
      beginnerSeatsLeft: json['beginnerSeatsLeft'] as int,
      gender: GenderCondition.values.firstWhere(
        (gender) => gender.apiName == json['genderCondition'],
        orElse: () => GenderCondition.any,
      ),
      matchTypes: {
        for (final type in MatchType.values)
          if ((json['matchTypes'] as List? ?? const []).contains(type.apiName))
            type,
      },
      feeWon: json['feeWon'] as int?,
      forMe: json['forMe'] == true,
    );
  }

  /// 아직 올리지 않은 미리보기에는 없다.
  final int? id;
  final MeetupType type;
  final MeetupStatus status;

  /// 한국 시간([toKorea]).
  final DateTime start;
  final DateTime end;
  final Area area;
  final String placeName;
  final List<MeetupSlot> slots;
  final List<GradeCount> composition;
  final int beginnerSeatsLeft;
  final GenderCondition gender;
  final Set<MatchType> matchTypes;

  /// `0`은 무료, `null`은 주최자가 적지 않은 것이다.
  final int? feeWon;
  final bool forMe;

  String get period => periodLabel(start, end);
  String get location => '${area.label} $placeName';
  String get fee => feeLabel(feeWon);
}

/// 상세 화면의 내용.
class MeetupDetail {
  const MeetupDetail({
    required this.meetup,
    required this.applicable,
    this.reason,
    this.description,
    this.hostNickname,
    this.application,
    this.participation,
    this.pendingCount,
    this.conflict,
    this.changes,
    this.version = 0,
    this.reserved = const [],
  });

  factory MeetupDetail.fromJson(Map<String, dynamic> json) {
    final eligibility = json['myEligibility'] as Map<String, dynamic>;
    final reason = eligibility['reason'];
    final application = json['myApplication'] as Map<String, dynamic>?;
    final participation = json['myParticipation'] as Map<String, dynamic>?;
    return MeetupDetail(
      meetup: Meetup.fromJson(json),
      applicable: eligibility['applicable'] as bool,
      reason: reason == null
          ? null
          : IneligibleReason.values.firstWhere(
              (value) => value.apiName == reason,
              orElse: () => IneligibleReason.unknown,
            ),
      description: json['description'] as String?,
      hostNickname:
          (json['host'] as Map<String, dynamic>?)?['nickname'] as String?,
      application: application == null
          ? null
          : ApplicationStatus.fromApi(application['status']),
      participation: participation == null
          ? null
          : MyParticipation.fromJson(participation),
      pendingCount: json['pendingApplicationCount'] as int?,
      conflict: ScheduleConflict.fromJson(
        json['scheduleConflict'] as Map<String, dynamic>?,
      ),
      changes: MeetupChanges.fromJson(application),
      version: json['version'] as int? ?? 0,
      reserved: [
        for (final item in _maps(json['reservedMembers'] ?? const <Object>[]))
          _gradeCount(item),
      ],
    );
  }

  final Meetup meetup;
  final bool applicable;
  final IneligibleReason? reason;
  final String? description;

  /// 비회원에게는 오지 않는다.
  final String? hostNickname;

  /// 내 신청과 참가의 가장 최근 기록.
  final ApplicationStatus? application;
  final MyParticipation? participation;

  /// 확인할 신청 수. 주최자에게만 온다.
  final int? pendingCount;
  final ScheduleConflict? conflict;

  /// 내가 신청한 뒤 바뀐 것.
  final MeetupChanges? changes;

  /// 글을 고칠 때마다 오르는 수. 고칠 때 함께 보낸다.
  final int version;

  /// 주최자가 이미 확보한 인원. 주최자에게만 온다.
  final List<GradeCount> reserved;

  /// 마감되거나 취소된 글은 이유가 [IneligibleReason.host]가 아닐 수 있다.
  bool get hosting => pendingCount != null || reason == IneligibleReason.host;

  /// 내 급수가 드는 구간.
  MeetupSlot? get mySlot =>
      meetup.slots.where((slot) => slot.myLevelInRange).firstOrNull;

  MyStanding? standing(DateTime now) => standingOf(
    application: application,
    participation: participation?.status,
    start: meetup.start,
    end: meetup.end,
    now: now,
  );
}

String feeLabel(int? won) => switch (won) {
  null => '참가비 미입력',
  0 => '무료',
  _ => '${_withCommas(won)}원',
};

String _withCommas(int value) =>
    '$value'.replaceAllMapped(RegExp(r'(?<=\d)(?=(\d{3})+$)'), (_) => ',');

GradeCount _gradeCount(Map<String, dynamic> json) => (
  grade: GradeApi.parse(json['skillLevel'] as String),
  count: json['count'] as int,
);

Iterable<Map<String, dynamic>> _maps(Object? list) =>
    (list! as List).cast<Map<String, dynamic>>();
