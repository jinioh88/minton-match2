import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import 'meetup.dart';
import 'meetup_repository.dart';
import 'participation.dart';

final participationRepositoryProvider = Provider<ParticipationRepository>(
  (ref) => ParticipationRepository(ref.watch(apiClientProvider)),
);

/// 신청, 승인, 참가, 마감과 취소, 내 모임.
class ParticipationRepository {
  ParticipationRepository(this._api);

  static const _meetups = '/api/v1/meetups';
  static const _applications = '/api/v1/applications';

  final ApiClient _api;

  Future<void> apply(int meetupId, String message) => _api.request(
    'POST',
    '$_meetups/$meetupId/applications',
    body: {'message': message.isEmpty ? null : message},
  );

  Future<void> withdraw(int meetupId) =>
      _api.request('DELETE', '$_meetups/$meetupId/applications/me');

  /// 승인을 기다리는 신청. 먼저 온 것부터.
  Future<List<Applicant>> applicants(int meetupId) async {
    final json = await _api.request('GET', '$_meetups/$meetupId/applications');
    return [
      for (final item in (json! as List).cast<Map<String, dynamic>>())
        Applicant.fromJson(item),
    ];
  }

  /// 이 신청이 승인됐는지. 승인된 뒤 참가를 취소했어도 `true`다.
  Future<bool> isApproved(int meetupId, int applicationId) async {
    final json = await _api.request(
      'GET',
      '$_meetups/$meetupId/applications',
      query: {'status': 'APPROVED'},
    );
    return (json! as List).cast<Map<String, dynamic>>().any(
      (item) => item['applicationId'] == applicationId,
    );
  }

  Future<void> approve(int applicationId) =>
      _api.request('POST', '$_applications/$applicationId/approve');

  Future<void> reject(int applicationId) =>
      _api.request('POST', '$_applications/$applicationId/reject');

  /// 취소한 사람과 내보낸 사람도 함께 온다.
  Future<List<Participant>> participants(int meetupId) async {
    final json = await _api.request(
      'GET',
      '$_meetups/$meetupId/participants',
      query: {'includeCanceled': true},
    );
    return [
      for (final item in (json! as List).cast<Map<String, dynamic>>())
        Participant.fromJson(item),
    ];
  }

  Future<void> remove(int participantId, RemovalReason reason) => _api.request(
    'POST',
    '/api/v1/participants/$participantId/remove',
    body: {'reason': reason.apiName},
  );

  /// 정말 내보내졌는지. 상대가 먼저 취소했으면 `false`다.
  Future<bool> isRemoved(int meetupId, int participantId) async =>
      (await participants(meetupId)).any(
        (person) =>
            person.id == participantId &&
            person.status == ParticipationStatus.removed,
      );

  /// 늦은 취소로 기록됐는지 돌려준다.
  Future<bool> leave(int meetupId) async {
    final json = await _api.request(
      'DELETE',
      '$_meetups/$meetupId/participants/me',
    );
    return (json! as Map<String, dynamic>)['lateCancellation'] as bool;
  }

  Future<void> close(int meetupId) =>
      _api.request('POST', '$_meetups/$meetupId/close');

  Future<void> cancel(int meetupId) =>
      _api.request('POST', '$_meetups/$meetupId/cancel');

  Future<({List<MyMeetup> items, String? nextCursor})> mine({
    required bool past,
    String? cursor,
  }) async {
    final json = await _api.request(
      'GET',
      '/api/v1/members/me/meetups',
      query: {'when': past ? 'PAST' : 'UPCOMING', 'cursor': ?cursor},
    ) as Map<String, dynamic>;
    return (
      items: [
        for (final item in (json['items'] as List).cast<Map<String, dynamic>>())
          MyMeetup.fromJson(item),
      ],
      nextCursor: json['nextCursor'] as String?,
    );
  }
}

/// 모임 관리 화면의 내용.
typedef MeetupManagement = ({
  MeetupDetail detail,
  List<Applicant> applicants,
  List<Participant> participants,
});

final meetupManagementProvider = FutureProvider.autoDispose
    .family<MeetupManagement, int>((ref, id) async {
      ref.watch(viewerProvider);
      final repository = ref.watch(participationRepositoryProvider);
      late final MeetupDetail detail;
      late final List<Applicant> applicants;
      late final List<Participant> participants;
      // 하나라도 실패하면 그 오류를 그대로 낸다.
      await Future.wait([
        ref
            .watch(meetupRepositoryProvider)
            .detail(id)
            .then((value) => detail = value),
        repository.applicants(id).then((value) => applicants = value),
        repository.participants(id).then((value) => participants = value),
      ]);
      return (
        detail: detail,
        applicants: applicants,
        participants: participants,
      );
    });

@immutable
class MyMeetupPages {
  const MyMeetupPages({
    required this.logouts,
    required this.items,
    required this.nextCursor,
    this.moreError,
  });

  /// 불러올 때의 [logoutCountProvider]. 지금과 다르면 앞사람의 목록이므로 보여주지 않는다.
  final int logouts;
  final List<MyMeetup> items;

  /// `null`이면 끝이다.
  final String? nextCursor;
  final Object? moreError;
}

/// 내 모임. 지난 모임이면 `true`로 부른다.
final myMeetupsProvider = AsyncNotifierProvider.autoDispose
    .family<MyMeetups, MyMeetupPages, bool>(MyMeetups.new);

class MyMeetups extends AsyncNotifier<MyMeetupPages> {
  MyMeetups(this.past);

  final bool past;
  List<MyMeetup>? _extending;

  @override
  Future<MyMeetupPages> build() async {
    final logouts = ref.watch(logoutCountProvider);
    ref.watch(viewerProvider);
    final page = await ref
        .watch(participationRepositoryProvider)
        .mine(past: past);
    return MyMeetupPages(
      logouts: logouts,
      items: page.items,
      nextCursor: page.nextCursor,
    );
  }

  Future<void> loadMore() async {
    final before = state.value;
    if (before == null || before.nextCursor == null || state.isLoading) return;
    if (identical(_extending, before.items)) return;
    _extending = before.items;
    if (before.moreError != null) state = AsyncData(_next(before));
    MyMeetupPages result;
    try {
      final page = await ref
          .read(participationRepositoryProvider)
          .mine(past: past, cursor: before.nextCursor);
      final known = {for (final item in before.items) item.meetup.id};
      result = MyMeetupPages(
        logouts: before.logouts,
        items: [
          ...before.items,
          for (final item in page.items)
            if (known.add(item.meetup.id)) item,
        ],
        nextCursor: page.nextCursor,
      );
    } on Object catch (error) {
      if (!ref.mounted) return;
      if (error is ApiException && error.code == 'INVALID_CURSOR') {
        ref.invalidateSelf();
        return;
      }
      result = _next(before, error);
    } finally {
      if (identical(_extending, before.items)) _extending = null;
    }
    if (!ref.mounted) return;
    // 기다리는 동안 새로 고쳤으면 버린다.
    final now = state.value;
    if (state.isLoading || now == null || now.items != before.items) return;
    state = AsyncData(result);
  }

  MyMeetupPages _next(MyMeetupPages before, [Object? error]) => MyMeetupPages(
    logouts: before.logouts,
    items: before.items,
    nextCursor: before.nextCursor,
    moreError: error,
  );
}
