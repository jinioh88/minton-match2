import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/korea_time.dart';
import '../profile/profile_repository.dart';
import 'meetup.dart';
import 'meetup_filter.dart';

final meetupRepositoryProvider = Provider<MeetupRepository>(
  (ref) => MeetupRepository(ref.watch(apiClientProvider)),
);

class MeetupRepository {
  MeetupRepository(this._api);

  static const _path = '/api/v1/meetups';

  final ApiClient _api;

  Future<({List<Meetup> items, String? nextCursor})> find(
    MeetupFilter filter, {
    required DateTime today,
    String? cursor,
  }) async {
    final range = filter.dateRange(today);
    final json = await _api.request(
      'GET',
      _path,
      query: {
        ...filter.toQuery(),
        if (range != null) ...{
          'dateFrom': apiDate(range.$1),
          'dateTo': apiDate(range.$2),
        },
        'cursor': ?cursor,
      },
    ) as Map<String, dynamic>;
    return (
      items: [
        for (final item in (json['items'] as List).cast<Map<String, dynamic>>())
          Meetup.fromJson(item),
      ],
      nextCursor: json['nextCursor'] as String?,
    );
  }

  /// 날짜마다 조건에 맞는 글의 수.
  Future<Map<DateTime, int>> calendar(MeetupFilter filter) async {
    final json = await _api.request(
      'GET',
      '$_path/calendar',
      query: filter.toQuery(),
    );
    return {
      for (final day in (json! as List).cast<Map<String, dynamic>>())
        DateTime.parse('${day['date']}T00:00:00Z'): day['count'] as int,
    };
  }

  Future<MeetupDetail> detail(int id) async => MeetupDetail.fromJson(
    (await _api.request('GET', '$_path/$id'))! as Map<String, dynamic>,
  );

  /// 올린 글의 번호를 돌려준다.
  Future<int> create(Map<String, dynamic> body) async {
    final json = await _api.request('POST', _path, body: body);
    return (json! as Map<String, dynamic>)['meetupId'] as int;
  }

  /// 바뀐 항목만 보낸다. [version]은 고치기 시작할 때 읽은 글의 것이다.
  Future<void> update(int id, int version, Map<String, dynamic> changes) => _api
      .request('PATCH', '$_path/$id', body: {'version': version, ...changes});
}

/// 누가 보고 있는지. 로그인 상태나 내 급수, 성별이 바뀌면 `forMe`와 정렬이 달라지므로
/// 모집 글을 읽는 곳은 모두 이 값을 지켜본다.
///
/// 갱신 토큰까지 만료되면 로그인 정보가 지워지고, 이 값이 바뀌어 비회원으로 다시 읽는다.
final viewerProvider = NotifierProvider<Viewer, (SessionStatus, int)>(
  Viewer.new,
);

class Viewer extends Notifier<(SessionStatus, int)> {
  @override
  (SessionStatus, int) build() {
    final status = ref.watch(sessionStatusProvider);
    if (status == SessionStatus.member) {
      ref.listen(myProfileProvider, (previous, next) {
        final before = previous?.value;
        final after = next.value;
        if (before == null || after == null) return;
        if (before.grade != after.grade || before.gender != after.gender) {
          state = (state.$1, state.$2 + 1);
        }
      });
    }
    return (status, 0);
  }
}

final meetupDetailProvider = FutureProvider.autoDispose
    .family<MeetupDetail, int>((ref, id) {
      ref.watch(viewerProvider);
      return ref.watch(meetupRepositoryProvider).detail(id);
    });

/// 달력에 점을 찍을 날. 날짜를 뺀 나머지 조건을 따른다.
final meetupDaysProvider = FutureProvider.autoDispose<Map<DateTime, int>>((
  ref,
) {
  ref.watch(viewerProvider);
  final filter = ref.watch(meetupFilterProvider).withDate(null);
  return ref.watch(meetupRepositoryProvider).calendar(filter);
});

@immutable
class MeetupPages {
  const MeetupPages({
    required this.filter,
    required this.viewer,
    required this.items,
    required this.nextCursor,
    this.moreError,
  });

  /// 이 목록을 불러올 때의 조건과 보는 사람. 지금과 다르면 화면에 보여주지 않는다.
  final MeetupFilter filter;
  final (SessionStatus, int) viewer;
  final List<Meetup> items;

  /// `null`이면 끝이다.
  final String? nextCursor;

  /// 이어서 불러오지 못한 이유.
  final Object? moreError;
}

final meetupListProvider = AsyncNotifierProvider<MeetupList, MeetupPages>(
  MeetupList.new,
);

class MeetupList extends AsyncNotifier<MeetupPages> {
  /// 지금 이어서 불러오는 목록. 조건이 바뀐 새 목록까지 막지 않도록 목록으로 구분한다.
  List<Meetup>? _extending;

  DateTime get _today => dayOf(toKorea(ref.read(clockProvider)()));

  @override
  Future<MeetupPages> build() async {
    final viewer = ref.watch(viewerProvider);
    final filter = ref.watch(meetupFilterProvider);
    final page = await ref
        .watch(meetupRepositoryProvider)
        .find(filter, today: _today);
    return MeetupPages(
      filter: filter,
      viewer: viewer,
      items: page.items,
      nextCursor: page.nextCursor,
    );
  }

  Future<void> loadMore() async {
    final before = state.value;
    if (before == null || before.nextCursor == null) return;
    if (identical(_extending, before.items) || state.isLoading) return;
    _extending = before.items;
    MeetupPages result;
    try {
      if (before.moreError != null) {
        state = AsyncData(_with(before, items: before.items));
      }
      final page = await ref
          .read(meetupRepositoryProvider)
          .find(before.filter, today: _today, cursor: before.nextCursor);
      final known = {for (final item in before.items) item.id};
      result = _with(
        before,
        items: [
          ...before.items,
          for (final item in page.items)
            if (known.add(item.id)) item,
        ],
        nextCursor: () => page.nextCursor,
      );
    } on Object catch (error) {
      if (error is ApiException && error.code == 'INVALID_CURSOR') {
        ref.invalidateSelf();
        return;
      }
      result = _with(before, items: before.items, moreError: error);
    } finally {
      if (identical(_extending, before.items)) _extending = null;
    }
    // 기다리는 동안 조건이 바뀌었거나 새로 고쳤으면 버린다.
    final now = state.value;
    if (state.isLoading || now == null || now.items != before.items) return;
    state = AsyncData(result);
  }

  MeetupPages _with(
    MeetupPages before, {
    required List<Meetup> items,
    String? Function()? nextCursor,
    Object? moreError,
  }) => MeetupPages(
    filter: before.filter,
    viewer: before.viewer,
    items: items,
    nextCursor: nextCursor == null ? before.nextCursor : nextCursor(),
    moreError: moreError,
  );
}
