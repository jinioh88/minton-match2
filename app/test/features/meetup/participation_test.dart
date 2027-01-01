import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/features/meetup/meetup.dart';
import 'package:minton_match/features/meetup/participation.dart';

import '../../support/fake_api.dart';

void main() {
  final start = DateTime.utc(2026, 12, 31, 14);
  final end = DateTime.utc(2026, 12, 31, 17);
  final before = DateTime.utc(2026, 12, 30);

  MyStanding? standing(
    ApplicationStatus? application, [
    ParticipationStatus? participation,
    DateTime? now,
  ]) => standingOf(
    application: application,
    participation: participation,
    start: start,
    end: end,
    now: now ?? before,
  );

  test('기록 하나로 정하는 상태', () {
    expect(standing(null), isNull);
    expect(standing(ApplicationStatus.pending), MyStanding.pending);
    expect(standing(ApplicationStatus.rejected), MyStanding.rejected);
    expect(standing(ApplicationStatus.expired), MyStanding.expired);
    expect(standing(ApplicationStatus.canceled), MyStanding.withdrawn);
    expect(
      standing(ApplicationStatus.canceledByHost),
      MyStanding.applicationCanceledByHost,
    );
  });

  test('승인된 신청은 참가의 상태를 따른다', () {
    const approved = ApplicationStatus.approved;
    const joined = ParticipationStatus.joined;
    expect(standing(approved, joined), MyStanding.joined);
    expect(standing(approved, joined, start), MyStanding.playing);
    expect(standing(approved, joined, end), MyStanding.played);
    expect(standing(approved, ParticipationStatus.canceled), MyStanding.left);
    expect(
      standing(approved, ParticipationStatus.canceledByHost),
      MyStanding.participationCanceledByHost,
    );
  });

  test('참가를 취소하고 다시 신청했으면 새 신청이 먼저다', () {
    const old = ParticipationStatus.canceled;
    expect(standing(ApplicationStatus.pending, old), MyStanding.pending);
    expect(standing(ApplicationStatus.rejected, old), MyStanding.rejected);
    expect(standing(ApplicationStatus.expired, old), MyStanding.expired);
    expect(
      standing(ApplicationStatus.canceledByHost, old),
      MyStanding.applicationCanceledByHost,
    );
    expect(
      standing(ApplicationStatus.approved, ParticipationStatus.joined),
      MyStanding.joined,
    );
  });

  test('시작했는데 아직 만료되지 않은 신청은 기간이 지난 것으로 본다', () {
    expect(
      standing(ApplicationStatus.pending, null, start),
      MyStanding.expired,
    );
  });

  test('모르는 값이 와도 읽는다', () {
    final detail = MeetupDetail.fromJson(
      detailJson({
        'myApplication': applicationJson('APPROVED'),
        'myParticipation': participationJson('REMOVED_BY_HOST'),
        'myEligibility': {'applicable': false, 'reason': 'ALREADY_APPLIED'},
        'scheduleConflict': {'kind': 'SOMETHING'},
      }),
    );
    expect(detail.standing(before), MyStanding.unknown);
    expect(detail.reason, IneligibleReason.unknown);
    expect(detail.conflict, isNull);
  });

  test('더해지는 값이 없는 상세도 읽는다', () {
    final detail = MeetupDetail.fromJson(detailJson());
    expect(detail.standing(before), isNull);
    expect(detail.hosting, isFalse);
    expect(detail.conflict, isNull);
  });

  test('내가 연 모임의 태그는 앞선 것 하나만 나온다', () {
    String tag(String status, int count, DateTime now) =>
        hostingTag(Meetup.fromJson(meetupJson({'status': status})), count, now);
    expect(tag('CANCELED', 3, before), '취소한 모임');
    expect(tag('CLOSED', 3, end), '내가 연 모임');
    expect(tag('CLOSED', 3, start), '진행 중');
    expect(tag('CLOSED', 3, before), '확인할 신청 3건');
    expect(tag('CLOSED', 0, before), '모집 마감');
    expect(tag('OPEN', 0, before), '모집 중');
  });
}
