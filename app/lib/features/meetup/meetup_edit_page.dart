import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../app/routes.dart';
import '../../components/empty_state.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/korea_time.dart';
import '../auth/member_gate.dart';
import '../profile/profile_repository.dart';
import 'meetup.dart';
import 'meetup_draft.dart';
import 'meetup_form_page.dart';
import 'meetup_repository.dart';

/// 수정 화면을 채울 글. 다른 화면이 읽어 둔 것은 지난 내용일 수 있어 늘 새로 읽는다.
final meetupEditSourceProvider = FutureProvider.autoDispose
    .family<MeetupDetail, int>((ref, id) {
      ref.watch(viewerProvider);
      return ref.watch(meetupRepositoryProvider).detail(id);
    });

/// 모집 글 수정. 모임 열기와 같은 세 단계다.
class MeetupEditPage extends ConsumerWidget {
  const MeetupEditPage({required this.id, super.key});

  static const _title = '모집 글 수정';

  final int id;

  @override
  Widget build(BuildContext context, WidgetRef ref) => MemberGate(
    title: _title,
    from: AppRoutes.edit(id),
    child: _MeetupEdit(id: id),
  );
}

class _MeetupEdit extends ConsumerWidget {
  const _MeetupEdit({required this.id});

  static const _title = MeetupEditPage._title;

  final int id;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(myProfileProvider);
    final source = ref.watch(meetupEditSourceProvider(id));
    final draft = ref.watch(meetupEditProvider);
    final me = profile.value;
    // 고치는 동안에는 글을 새로 읽어도 고치던 내용을 바꾸지 않는다.
    if (me != null &&
        !(draft?.closed ?? true) &&
        draft?.original?.id == id &&
        draft?.original?.memberId == me.memberId) {
      return MeetupForm(key: ObjectKey(draft), me: me, draft: draft!);
    }
    final error = profile.error ?? source.error;
    if (error != null && !profile.isLoading && !source.isLoading) {
      return PageLayout(
        title: _title,
        children: [
          LoadError(
            message: errorMessage(error),
            onRetry: () {
              ref
                ..invalidate(myProfileProvider)
                ..invalidate(meetupEditSourceProvider(id));
            },
          ),
        ],
      );
    }
    final detail = source.value;
    if (me == null || detail == null || source.isLoading) {
      return const PageLayout(title: _title, children: [AppLoading()]);
    }
    final now = toKorea(ref.read(clockProvider)());
    final blocked = !detail.hosting
        ? '내가 연 모임만 수정할 수 있어요'
        : detail.meetup.status == MeetupStatus.canceled
        ? '취소한 모임은 수정할 수 없어요'
        : !now.isBefore(detail.meetup.start)
        ? '시작한 모임은 수정할 수 없어요'
        : null;
    if (blocked != null) {
      return PageLayout(
        title: _title,
        children: [EmptyState(title: '수정할 수 없어요', message: blocked)],
      );
    }
    return _Start(
      key: ObjectKey(detail),
      onStart: () => ref
          .read(meetupEditProvider.notifier)
          .start(detail, memberId: me.memberId),
    );
  }
}

/// 읽은 글로 고치기를 시작한다. 그리는 중에는 상태를 바꿀 수 없어 다음 순간에 한다.
class _Start extends StatefulWidget {
  const _Start({required this.onStart, super.key});

  final VoidCallback onStart;

  @override
  State<_Start> createState() => _StartState();
}

class _StartState extends State<_Start> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      // 나가는 중이면 시작하지 않는다.
      if (mounted && (ModalRoute.of(context)?.isActive ?? true)) {
        widget.onStart();
      }
    });
  }

  @override
  Widget build(BuildContext context) =>
      const PageLayout(title: MeetupEditPage._title, children: [AppLoading()]);
}
