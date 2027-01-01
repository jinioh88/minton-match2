import 'package:minton_design_tokens/tokens.dart';

import '../../core/korea_time.dart';
import '../../core/reference/reference_data.dart';
import '../profile/profile.dart';
import 'meetup.dart';

/// 주최자에게 남기는 한마디의 길이.
const maxApplicationMessageLength = 200;

/// 시작까지 이만큼 남지 않았을 때 취소하면 늦은 취소다.
const lateCancellationWindow = Duration(hours: 24);

enum ApplicationStatus {
  pending('PENDING'),
  approved('APPROVED'),
  rejected('REJECTED'),
  canceled('CANCELED'),
  expired('EXPIRED'),
  canceledByHost('CANCELED_BY_HOST'),

  /// 이 앱이 모르는 값.
  unknown('');

  const ApplicationStatus(this.apiName);

  factory ApplicationStatus.fromApi(Object? name) => values.firstWhere(
    (status) => status.apiName == name,
    orElse: () => unknown,
  );

  final String apiName;
}

enum ParticipationStatus {
  joined('JOINED'),
  canceled('CANCELED'),
  canceledByHost('CANCELED_BY_HOST'),

  /// 이 앱이 모르는 값. 주최자가 내보낸 것(S11의 나머지)이 나중에 더해진다.
  unknown('');

  const ParticipationStatus(this.apiName);

  factory ParticipationStatus.fromApi(Object? name) => values.firstWhere(
    (status) => status.apiName == name,
    orElse: () => unknown,
  );

  final String apiName;
}

/// 내 참가 기록.
class MyParticipation {
  const MyParticipation({required this.status, required this.lateFrom});

  factory MyParticipation.fromJson(Map<String, dynamic> json) =>
      MyParticipation(
        status: ParticipationStatus.fromApi(json['status']),
        lateFrom: toKorea(
          DateTime.parse(json['lateCancellationFrom'] as String),
        ),
      );

  final ParticipationStatus status;

  /// 이때부터 취소하면 늦은 취소로 기록된다. 한국 시간([toKorea]).
  final DateTime lateFrom;
}

/// 화면에 보여줄 내 신청이나 참가의 상태.
enum MyStanding {
  pending('승인 대기', '승인을 기다리고 있어요', '결과는 내 모임에서 볼 수 있어요. 승인 전에는 자유롭게 취소할 수 있어요'),
  rejected('함께하지 못해요', '이번에는 함께하지 못해요', '다른 모임에서 함께 칠 사람을 찾아보세요'),
  expired('기간이 지났어요', '신청 기간이 지났어요', '모임이 시작될 때까지 승인되지 않았어요'),
  withdrawn('신청 취소함', null, null),
  applicationCanceledByHost('취소된 모임', '주최자가 모임을 취소했어요', null),
  joined('참가 확정', '참가가 확정됐어요', '시간과 장소를 확인해 주세요'),
  playing('진행 중', '모임이 진행 중이에요', '시작한 모임은 취소할 수 없어요'),
  played('참가한 모임', '참가한 모임이에요', null),
  left('참가 취소함', null, null),
  participationCanceledByHost('취소된 모임', '주최자가 모임을 취소했어요', '내 취소 기록에는 남지 않아요'),
  unknown('상태를 확인할 수 없어요', '상태를 확인할 수 없어요', null);

  const MyStanding(this.tag, this.title, this.message);

  final String tag;

  /// 상세의 맨 위에 보일 말. 내가 취소했으면 없고, 처음 보는 사람과 같은 화면이 나온다.
  final String? title;
  final String? message;

  bool get canceledByHost =>
      this == applicationCanceledByHost || this == participationCanceledByHost;
}

/// 신청과 참가 기록에서 내 상태를 정한다. 기록이 없으면 `null`이다.
///
/// 취소하고 다시 신청하면 옛 참가 기록이 새 신청과 함께 온다. 승인되지 않은 신청은 참가로
/// 이어지지 않았으므로 그 신청이 가장 나중 일이다.
MyStanding? standingOf({
  required ApplicationStatus? application,
  required ParticipationStatus? participation,
  required DateTime start,
  required DateTime end,
  required DateTime now,
}) {
  final started = !now.isBefore(start);
  return switch ((application, participation)) {
    (null, null) => null,
    // 서버가 1분마다 만료시키므로 시작 직후에는 아직 기다리는 중으로 온다.
    (ApplicationStatus.pending, _) =>
      started ? MyStanding.expired : MyStanding.pending,
    (ApplicationStatus.rejected, _) => MyStanding.rejected,
    (ApplicationStatus.expired, _) => MyStanding.expired,
    (ApplicationStatus.canceled, _) => MyStanding.withdrawn,
    (ApplicationStatus.canceledByHost, _) =>
      MyStanding.applicationCanceledByHost,
    (ApplicationStatus.unknown, _) => MyStanding.unknown,
    (_, ParticipationStatus.joined) =>
      !started
          ? MyStanding.joined
          : now.isBefore(end)
          ? MyStanding.playing
          : MyStanding.played,
    (_, ParticipationStatus.canceled) => MyStanding.left,
    (_, ParticipationStatus.canceledByHost) =>
      MyStanding.participationCanceledByHost,
    (_, ParticipationStatus.unknown || null) => MyStanding.unknown,
  };
}

/// 같은 시간에 겹치는 내 모임.
class ScheduleConflict {
  const ScheduleConflict({required this.going, this.meetupId});

  /// 겹치는 모임이 없거나 모르는 종류면 `null`이다.
  static ScheduleConflict? fromJson(Map<String, dynamic>? json) {
    final kind = json?['kind'];
    if (kind != 'APPLIED' && kind != 'GOING') return null;
    return ScheduleConflict(
      going: kind == 'GOING',
      meetupId: json!['meetupId'] as int?,
    );
  }

  /// 참가하거나 연 모임이면 `true`, 신청만 했으면 `false`다.
  final bool going;
  final int? meetupId;

  String get message => going ? '같은 시간에 가기로 한 모임이 있어요' : '같은 시간에 신청한 모임이 있어요';
}

/// 주최자가 보는 신청자.
class Applicant {
  const Applicant({
    required this.applicationId,
    required this.nickname,
    required this.gender,
    required this.appliedGrade,
    required this.currentGrade,
    required this.slotId,
    required this.participationCount,
    required this.noShowCount,
    required this.playedTogetherCount,
    required this.firstTime,
    required this.joinedAt,
    this.gradeChangedAt,
    this.message,
    this.careerMonths,
    this.lessonMonths,
    this.introduction,
  });

  factory Applicant.fromJson(Map<String, dynamic> json) {
    final stats = json['stats'] as Map<String, dynamic>;
    final changedAt = json['skillLevelUpdatedAt'] as String?;
    return Applicant(
      applicationId: json['applicationId'] as int,
      nickname: json['nickname'] as String,
      gender: Gender.fromApi(json['gender'] as String),
      appliedGrade: GradeApi.parse(json['appliedSkillLevel'] as String),
      currentGrade: GradeApi.parse(json['currentSkillLevel'] as String),
      slotId: (json['slot'] as Map<String, dynamic>)['slotId'] as int,
      participationCount: stats['participationCount'] as int,
      noShowCount: stats['noShowCount'] as int,
      playedTogetherCount: stats['playedTogetherCount'] as int,
      firstTime: stats['firstTime'] as bool,
      joinedAt: toKorea(DateTime.parse(stats['joinedAt'] as String)),
      gradeChangedAt: changedAt == null
          ? null
          : toKorea(DateTime.parse(changedAt)),
      message: json['message'] as String?,
      careerMonths: json['careerMonths'] as int?,
      lessonMonths: json['lessonMonths'] as int?,
      introduction: json['introduction'] as String?,
    );
  }

  final int applicationId;
  final String nickname;
  final Gender gender;

  /// 신청할 때의 급수. 구간은 이 급수로 정해졌다.
  final Grade appliedGrade;
  final Grade currentGrade;

  /// 신청한 구간. 남은 자리는 모집 글 상세의 구간에서 본다.
  final int slotId;
  final int participationCount;
  final int noShowCount;
  final int playedTogetherCount;
  final bool firstTime;
  final DateTime joinedAt;

  /// 급수를 마지막으로 바꾼 날. 바꾼 적이 없으면 `null`이다.
  final DateTime? gradeChangedAt;
  final String? message;
  final int? careerMonths;
  final int? lessonMonths;
  final String? introduction;
}

/// 주최자가 보는 참가자.
class Participant {
  const Participant({
    required this.nickname,
    required this.grade,
    required this.status,
    required this.lateCancellation,
  });

  factory Participant.fromJson(Map<String, dynamic> json) => Participant(
    nickname: json['nickname'] as String,
    grade: GradeApi.parse(json['skillLevel'] as String),
    status: ParticipationStatus.fromApi(json['status']),
    lateCancellation: json['lateCancellation'] == true,
  );

  final String nickname;
  final Grade grade;
  final ParticipationStatus status;
  final bool lateCancellation;
}

/// 내 모임 한 건.
class MyMeetup {
  const MyMeetup({
    required this.meetup,
    required this.hosting,
    required this.pendingCount,
    this.application,
    this.participation,
  });

  factory MyMeetup.fromJson(Map<String, dynamic> json) {
    final application = json['myApplication'] as Map<String, dynamic>?;
    final participation = json['myParticipation'] as Map<String, dynamic>?;
    return MyMeetup(
      meetup: Meetup.fromJson(json['meetup'] as Map<String, dynamic>),
      hosting: (json['roles'] as List).contains('HOST'),
      pendingCount: json['pendingApplicationCount'] as int? ?? 0,
      application: application == null
          ? null
          : ApplicationStatus.fromApi(application['status']),
      participation: participation == null
          ? null
          : ParticipationStatus.fromApi(participation['status']),
    );
  }

  final Meetup meetup;
  final bool hosting;

  /// 내가 연 모임의 확인할 신청 수.
  final int pendingCount;
  final ApplicationStatus? application;
  final ParticipationStatus? participation;

  MyStanding standing(DateTime now) =>
      standingOf(
        application: application,
        participation: participation,
        start: meetup.start,
        end: meetup.end,
        now: now,
      ) ??
      MyStanding.unknown;
}

/// 내가 연 모임의 태그. 하나만 보여준다.
String hostingTag(Meetup meetup, int pendingCount, DateTime now) {
  if (meetup.status == MeetupStatus.canceled) return '취소한 모임';
  if (!now.isBefore(meetup.end)) return '내가 연 모임';
  if (!now.isBefore(meetup.start)) return '진행 중';
  if (pendingCount > 0) return '확인할 신청 $pendingCount건';
  return meetup.status == MeetupStatus.open ? '모집 중' : '모집 마감';
}
