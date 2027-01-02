import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/app_chip.dart';
import '../../components/app_tag.dart';
import '../../components/empty_state.dart';
import '../../components/page_layout.dart';
import '../../components/paged_list.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/korea_time.dart';
import '../auth/member_gate.dart';
import '../meetup/meetup_card.dart';
import '../meetup/meetup_form_page.dart';
import '../meetup/participation.dart';
import '../meetup/participation_repository.dart';

/// 내 모임(A10). 신청하거나 참가하거나 연 모임을 함께 본다.
class MyMeetupsPage extends StatelessWidget {
  const MyMeetupsPage({super.key});

  @override
  Widget build(BuildContext context) => const MemberGate(
    title: '내 모임',
    from: AppRoutes.myMeetups,
    child: _MyMeetups(),
  );
}

class _MyMeetups extends ConsumerStatefulWidget {
  const _MyMeetups();

  @override
  ConsumerState<_MyMeetups> createState() => _MyMeetupsState();
}

class _MyMeetupsState extends ConsumerState<_MyMeetups> {
  late final AppLifecycleListener _lifecycle;
  bool _past = false;

  @override
  void initState() {
    super.initState();
    // 알림이 없어 결과를 여기서 확인하므로, 앱으로 돌아오면 새로 읽는다.
    _lifecycle = AppLifecycleListener(
      onResume: () => ref.invalidate(myMeetupsProvider),
    );
  }

  @override
  void dispose() {
    _lifecycle.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('내 모임'),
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
          Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: AppSpace.xl,
              vertical: AppSpace.sm,
            ),
            child: Wrap(
              spacing: AppSpace.sm,
              children: [
                for (final (label, past) in [('예정', false), ('지난', true)])
                  AppChip(
                    label: label,
                    selected: _past == past,
                    onTap: () => setState(() => _past = past),
                  ),
              ],
            ),
          ),
          Expanded(
            child: RefreshIndicator(
              onRefresh: () async {
                ref.invalidate(myMeetupsProvider(_past));
                try {
                  await ref.read(myMeetupsProvider(_past).future);
                } on Object {
                  // 이유는 목록 위에 나온다.
                }
              },
              child: _list(),
            ),
          ),
        ],
      ),
    ),
  );

  Widget _list() {
    final provider = myMeetupsProvider(_past);
    final list = ref.watch(provider);
    final pages = switch (list.value) {
      final value? when value.logouts == ref.watch(logoutCountProvider) =>
        value,
      _ => null,
    };
    final error = list.isLoading ? null : list.error;
    final now = toKorea(ref.read(clockProvider)());
    return PagedList(
      key: ValueKey(_past),
      leading: [
        if (error != null)
          LoadError(
            message: errorMessage(error),
            onRetry: () => ref.invalidate(provider),
          )
        else if (pages == null)
          const AppLoading()
        else if (pages.items.isEmpty && pages.nextCursor == null)
          _empty(),
      ],
      items: pages?.items ?? const <MyMeetup>[],
      hasMore: pages?.nextCursor != null,
      moreError: pages?.moreError,
      onLoadMore: () => ref.read(provider.notifier).loadMore(),
      itemBuilder: (context, item) => MeetupCard(
        meetup: item.meetup,
        tag: _tag(item, now),
        note: _note(item, now),
        onTap: () => context.push(
          item.hosting
              ? AppRoutes.manage(item.meetup.id!)
              : AppRoutes.meetup(item.meetup.id!),
        ),
      ),
    );
  }

  /// 신청한 뒤 바뀐 것. 모임이 시작될 때까지 보여준다.
  static String? _note(MyMeetup item, DateTime now) =>
      switch (item.standing(now)) {
        MyStanding.pending || MyStanding.joined => item.changes?.summary,
        _ => null,
      };

  static AppTag _tag(MyMeetup item, DateTime now) {
    if (item.hosting) {
      return AppTag(hostingTag(item.meetup, item.pendingCount, now));
    }
    final standing = item.standing(now);
    return AppTag(
      standing.tag,
      kind: switch (standing) {
        MyStanding.joined => AppTagKind.done,
        MyStanding.rejected ||
        MyStanding.removed ||
        MyStanding.applicationCanceledByHost ||
        MyStanding.participationCanceledByHost => AppTagKind.negative,
        _ => AppTagKind.basic,
      },
    );
  }

  Widget _empty() => _past
      ? const EmptyState(title: '지난 모임이 없어요', message: '끝난 모임이 여기에 모여요.')
      : EmptyState(
          title: '예정된 모임이 없어요',
          message: '모임을 찾아 신청하거나 직접 열어 보세요.',
          actions: [
            AppButton(
              label: '모임 찾아보기',
              onPressed: () => context.go(AppRoutes.find),
            ),
            AppButton(
              label: '모임 열기',
              kind: AppButtonKind.secondary,
              onPressed: () => openMeetupForm(context, ref),
            ),
          ],
        );
}
