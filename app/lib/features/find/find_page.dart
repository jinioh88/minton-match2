import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/app_chip.dart';
import '../../components/empty_state.dart';
import '../../components/page_layout.dart';
import '../../components/paged_list.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/push/push_service.dart';
import '../meetup/meetup.dart';
import '../meetup/meetup_card.dart';
import '../meetup/meetup_filter.dart';
import '../meetup/meetup_form_page.dart';
import '../meetup/meetup_repository.dart';
import '../profile/profile_repository.dart';
import '../push/push_guide_page.dart';
import '../push/push_registration.dart';
import 'filter_bar.dart';

/// 모임 찾기(A01).
class FindPage extends ConsumerWidget {
  const FindPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('모임 찾기'),
        actions: [
          // 제목 줄은 높이가 정해져 있어 글자를 끝까지 키우지 않는다.
          MediaQuery.withClampedTextScaling(
            maxScaleFactor: 1.3,
            child: AppChip(
              label: '모임 열기',
              selected: false,
              onTap: () => openMeetupForm(context, ref),
            ),
          ),
          const SizedBox(width: AppSpace.xl),
        ],
      ),
      body: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const FilterBar(),
            Expanded(
              child: RefreshIndicator(
                onRefresh: () async {
                  ref.invalidate(meetupListProvider);
                  try {
                    await ref.read(meetupListProvider.future);
                  } on Object {
                    // 이유는 목록 위에 나온다.
                  }
                },
                child: const _MeetupList(),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _MeetupList extends ConsumerWidget {
  const _MeetupList();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final list = ref.watch(meetupListProvider);
    final filter = ref.watch(meetupFilterProvider);
    final viewer = ref.watch(viewerProvider);
    // 조건이나 로그인 상태가 바뀌었으면 앞의 목록은 보여주지 않는다.
    final pages = switch (list.value) {
      final value? when value.filter == filter && value.viewer == viewer =>
        value,
      _ => null,
    };
    final error = list.isLoading ? null : list.error;

    return PagedList(
      leading: [
        if (error != null)
          LoadError(
            message: errorMessage(error),
            onRetry: () => ref.invalidate(meetupListProvider),
          )
        else if (pages == null)
          const AppLoading()
        else if (pages.items.isEmpty && pages.nextCursor == null)
          _Empty(filtered: !filter.isEmpty),
      ],
      items: pages?.items ?? const <Meetup>[],
      hasMore: pages?.nextCursor != null,
      moreError: pages?.moreError,
      onLoadMore: () => ref.read(meetupListProvider.notifier).loadMore(),
      itemBuilder: (context, meetup) => MeetupCard(
        meetup: meetup,
        onTap: () => context.go(AppRoutes.meetup(meetup.id!)),
      ),
    );
  }
}

class _Empty extends ConsumerWidget {
  const _Empty({required this.filtered});

  final bool filtered;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final push = ref.watch(pushProvider);
    final status = ref.watch(sessionStatusProvider);
    final member = status == SessionStatus.member;
    final me = member ? ref.watch(myProfileProvider).value : null;
    // 빈자리 알림은 찾기 조건이 아니라 프로필의 급수와 동네로 온다.
    final notice = switch (me) {
      _ when push == PushPermission.unavailable => null,
      final me? =>
        '내 급수(${me.grade.label})와 '
            '선호 동네(${me.areas.map((area) => area.label).join(', ')})에 '
            '자리가 나면 알려 ${push.off ? '드릴 수 있어요' : '드려요'}',
      null when !member => '가입하면 내 급수와 동네에 자리가 날 때 알려 드려요',
      null => null,
    };
    return EmptyState(
      title: filtered ? '조건에 맞는 모임이 아직 없어요' : '아직 열린 모임이 없어요',
      message: filtered
          ? '조건을 넓히거나, 직접 모임을 열어 사람을 모을 수 있어요.'
          : '첫 모임을 열어 함께 칠 사람을 모아 보세요.',
      note: notice,
      actions: [
        AppButton(
          label: '모임 열기',
          onPressed: () => openMeetupForm(context, ref),
        ),
        if (notice != null && (push.off || !member))
          AppButton(
            label: '빈자리 알림 받기',
            kind: AppButtonKind.secondary,
            onPressed: () => context.push(switch (status) {
              SessionStatus.member => PushGuideReason.seat.route,
              SessionStatus.guest => AppRoutes.withFrom(
                AppRoutes.login,
                PushGuideReason.seat.route,
              ),
              SessionStatus.profileRequired => AppRoutes.withFrom(
                AppRoutes.profileSetup,
                PushGuideReason.seat.route,
              ),
            }),
          ),
        if (filtered)
          AppButton(
            label: '조건 모두 지우기',
            kind: AppButtonKind.secondary,
            onPressed: () => ref
                .read(chosenFilterProvider.notifier)
                .set(const MeetupFilter()),
          ),
      ],
    );
  }
}
