import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/app_chip.dart';
import '../../components/empty_state.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../meetup/meetup_card.dart';
import '../meetup/meetup_filter.dart';
import '../meetup/meetup_form_page.dart';
import '../meetup/meetup_repository.dart';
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

    final leading = <Widget>[
      if (error != null)
        LoadError(
          message: errorMessage(error),
          onRetry: () => ref.invalidate(meetupListProvider),
        )
      else if (pages == null)
        const AppLoading()
      else if (pages.items.isEmpty && pages.nextCursor == null)
        _Empty(filtered: !filter.isEmpty),
    ];
    final items = pages?.items ?? const [];
    final hasMore = pages?.nextCursor != null;

    return ListView.separated(
      physics: const AlwaysScrollableScrollPhysics(),
      padding: const EdgeInsets.fromLTRB(
        AppSpace.xl,
        AppSpace.sm,
        AppSpace.xl,
        AppSpace.xxl,
      ),
      itemCount: leading.length + items.length + (hasMore ? 1 : 0),
      separatorBuilder: (_, _) => const SizedBox(height: AppSpace.md),
      itemBuilder: (context, index) {
        if (index < leading.length) return leading[index];
        final i = index - leading.length;
        if (i < items.length) {
          final meetup = items[i];
          return MeetupCard(
            meetup: meetup,
            onTap: () => context.go(AppRoutes.meetup(meetup.id!)),
          );
        }
        void loadMore() => ref.read(meetupListProvider.notifier).loadMore();
        return pages!.moreError == null
            // 이어 붙인 목록마다 새로 만들어야 다음 쪽을 다시 부른다.
            ? _MoreLoader(key: ObjectKey(items), onVisible: loadMore)
            : LoadError(
                message: errorMessage(pages.moreError!),
                onRetry: loadMore,
              );
      },
    );
  }
}

/// 목록 끝에 다가오면 다음 쪽을 부른다.
class _MoreLoader extends StatefulWidget {
  const _MoreLoader({required this.onVisible, super.key});

  final VoidCallback onVisible;

  @override
  State<_MoreLoader> createState() => _MoreLoaderState();
}

class _MoreLoaderState extends State<_MoreLoader> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) widget.onVisible();
    });
  }

  @override
  Widget build(BuildContext context) => const AppLoading();
}

class _Empty extends ConsumerWidget {
  const _Empty({required this.filtered});

  final bool filtered;

  @override
  Widget build(BuildContext context, WidgetRef ref) => EmptyState(
    title: filtered ? '조건에 맞는 모임이 아직 없어요' : '아직 열린 모임이 없어요',
    message: filtered
        ? '조건을 넓히거나, 직접 모임을 열어 사람을 모을 수 있어요.'
        : '첫 모임을 열어 함께 칠 사람을 모아 보세요.',
    actions: [
      AppButton(label: '모임 열기', onPressed: () => openMeetupForm(context, ref)),
      if (filtered)
        AppButton(
          label: '조건 모두 지우기',
          kind: AppButtonKind.secondary,
          onPressed: () =>
              ref.read(chosenFilterProvider.notifier).set(const MeetupFilter()),
        ),
    ],
  );
}
