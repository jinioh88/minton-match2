import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/app_toast.dart';
import '../../components/empty_state.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/korea_time.dart';
import '../profile/profile_repository.dart';
import 'apply_page.dart';
import 'change_box.dart';
import 'grade_line.dart';
import 'meetup.dart';
import 'meetup_action.dart';
import 'meetup_filter.dart';
import 'meetup_repository.dart';
import 'participation.dart';
import 'participation_repository.dart';
import 'slot_row.dart';

/// 모집 글 상세(A02).
class MeetupDetailPage extends ConsumerStatefulWidget {
  const MeetupDetailPage({
    required this.id,
    this.fromManage = false,
    super.key,
  });

  static const _title = '모집 글';

  final int id;

  /// 모임 관리에서 열었으면 `모임 관리`는 그 화면으로 돌아간다.
  final bool fromManage;

  @override
  ConsumerState<MeetupDetailPage> createState() => _MeetupDetailPageState();
}

class _MeetupDetailPageState extends ConsumerState<MeetupDetailPage>
    with MeetupAction {
  static const _title = MeetupDetailPage._title;

  int get id => widget.id;
  DateTime get _now => toKorea(ref.read(clockProvider)());

  Future<void> _withdraw(Meetup meetup) async {
    final confirmed = await showConfirmSheet(
      context,
      title: '신청을 취소할까요?',
      message: meetup.status == MeetupStatus.open
          ? '자리가 남아 있으면 다시 신청할 수 있어요'
          : _noReapply,
      confirmLabel: '신청 취소하기',
    );
    if (!confirmed || !mounted) return;
    final done = await act(
      'withdraw',
      id,
      send: () => ref.read(participationRepositoryProvider).withdraw(id),
      failTitle: '취소하지 못했어요',
      doneCodes: const {'APPLICATION_NOT_FOUND'},
    );
    if (done && mounted) showAppToast(context, '신청을 취소했어요');
  }

  Future<void> _leave(Meetup meetup, MyParticipation participation) async {
    final confirmed = await showConfirmSheet(
      context,
      title: '참가를 취소할까요?',
      message: [
        participation.lateExempt
            ? '일시나 장소가 바뀐 모임이라 늦은 취소로 기록되지 않아요.'
            : participation.lateAt(_now)
            ? '시작까지 24시간이 남지 않아 늦은 취소로 기록돼요.'
            : '지금 취소하면 늦은 취소로 기록되지 않아요.',
        meetup.status == MeetupStatus.open ? '자리는 다른 사람에게 열려요' : _noReapply,
      ].join(' '),
      confirmLabel: '참가 취소하기',
    );
    if (!confirmed || !mounted) return;
    // 답을 놓친 뒤 다시 보냈을 때는 응답이 없으므로 보낸 시각으로 판단한다.
    var late = participation.lateAt(_now);
    final done = await act(
      'leave',
      id,
      send: () async =>
          late = await ref.read(participationRepositoryProvider).leave(id),
      failTitle: '취소하지 못했어요',
      doneCodes: const {'PARTICIPATION_NOT_FOUND'},
    );
    if (done && mounted) {
      showAppToast(context, '참가를 취소했어요${late ? '. 늦은 취소로 기록됐어요' : ''}');
    }
  }

  /// 그 모임의 날짜와 동네로 찾는다. 날짜가 지났으면 동네만 고른다.
  void _findSimilar(Meetup meetup) {
    final day = dayOf(meetup.start);
    final filter = MeetupFilter(areaCodes: {meetup.area.code});
    ref
        .read(chosenFilterProvider.notifier)
        .set(
          day.isBefore(dayOf(_now))
              ? filter
              : filter.withDate(DateChoice.day, day),
        );
    context.go(AppRoutes.find);
  }

  void _manage() {
    if (widget.fromManage) {
      context.pop();
    } else {
      context.push(AppRoutes.manage(id, fromDetail: true));
    }
  }

  Widget? _footer(MeetupDetail detail, Grade? myGrade) {
    if (detail.hosting) return AppButton(label: '모임 관리', onPressed: _manage);
    final meetup = detail.meetup;
    if (meetup.status == MeetupStatus.canceled) return _otherMeetups(context);
    switch (detail.standing(_now)) {
      case MyStanding.pending:
        return AppButton(
          label: '신청 취소',
          kind: AppButtonKind.danger,
          loading: acting != null,
          onPressed: () => _withdraw(meetup),
        );
      case MyStanding.joined:
        return AppButton(
          label: '참가 취소',
          kind: AppButtonKind.danger,
          loading: acting != null,
          onPressed: () => _leave(meetup, detail.participation!),
        );
      case MyStanding.rejected || MyStanding.removed:
        return AppButton(
          label: '비슷한 모임 보기',
          onPressed: () => _findSimilar(meetup),
        );
      case MyStanding.expired ||
          MyStanding.applicationCanceledByHost ||
          MyStanding.participationCanceledByHost:
        return _otherMeetups(context);
      case MyStanding.playing || MyStanding.played || MyStanding.unknown:
        return null;
      case MyStanding.withdrawn || MyStanding.left || null:
        return AppButton(
          label: applyLabel(detail, myGrade),
          onPressed: canStartApply(detail)
              ? () => startApply(context, ref, id)
              : null,
        );
    }
  }

  @override
  Widget build(BuildContext context) {
    final detail = ref.watch(meetupDetailProvider(id));
    final myGrade = ref.watch(sessionStatusProvider) == SessionStatus.member
        ? ref.watch(myProfileProvider).value?.grade
        : null;
    Future<void> refresh() async {
      ref.invalidate(meetupDetailProvider(id));
      try {
        await ref.read(meetupDetailProvider(id).future);
      } on Object {
        // 이유는 화면에 나온다.
      }
    }

    // 로그인 상태가 바뀌어 다시 읽는 동안에는 앞의 내용(주최자 등)을 보여주지 않는다.
    if (detail.isReloading) return const _Loading();
    return switch (detail) {
      AsyncError(:final error)
          when error is ApiException && error.status == 404 =>
        PageLayout(
          title: _title,
          footer: _otherMeetups(context),
          children: const [
            EmptyState(title: '모임을 찾을 수 없어요', message: '주소가 잘못됐거나 없어진 모임이에요.'),
          ],
        ),
      AsyncError(:final error) => PageLayout(
        title: _title,
        children: [
          LoadError(
            message: errorMessage(error),
            onRetry: () => ref.invalidate(meetupDetailProvider(id)),
          ),
        ],
      ),
      AsyncValue(:final value?) => PageLayout(
        title: _title,
        onRefresh: refresh,
        error: actionError,
        footer: _footer(value, myGrade),
        children: _content(value, _now),
      ),
      _ => const _Loading(),
    };
  }

  static Widget _otherMeetups(BuildContext context) =>
      AppButton(label: '다른 모임 보기', onPressed: () => context.go(AppRoutes.find));

  static List<Widget> _content(MeetupDetail detail, DateTime now) {
    final meetup = detail.meetup;
    final canceled = meetup.status == MeetupStatus.canceled;
    final description = detail.description?.trim() ?? '';
    final standing = detail.standing(now);
    // 취소된 글에서는 거절된 신청 같은 지난 일보다 취소됐다는 것이 먼저다.
    final (title, message) = canceled && !(standing?.canceledByHost ?? false)
        ? ('취소된 모임이에요', null)
        : (standing?.title, standing?.message);
    final reason = standing == MyStanding.removed
        ? detail.participation?.removalReason
        : null;
    final changes = switch (standing) {
      MyStanding.pending || MyStanding.joined when !canceled => detail.changes,
      _ => null,
    };
    return [
      if (title != null) ...[
        Semantics(header: true, child: Text(title, style: AppText.display)),
        if (message != null) ...[
          const SizedBox(height: AppSpace.xs),
          Text(
            reason == null ? message : '이유: ${reason.label}. $message',
            style: AppText.body.copyWith(color: AppColors.textSecondary),
          ),
        ],
        const SizedBox(height: AppSpace.lg),
      ],
      if (changes != null) ...[
        ChangeBox(changes: changes, meetup: meetup),
        const SizedBox(height: AppSpace.lg),
      ],
      Text(
        meetup.period,
        style: title == null ? AppText.display : AppText.cardTitle,
      ),
      const SizedBox(height: AppSpace.xs),
      Text(meetup.location, style: AppText.body),
      Text(
        [
          meetup.type.label,
          meetup.fee,
          '성별 ${meetup.gender.label}',
          for (final type in meetup.matchTypes) type.label,
        ].join(' · '),
        style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
      ),
      if (!canceled) ...[
        const SizedBox(height: AppSpace.xxl),
        Text(
          '지금 모인 사람 '
          '${meetup.composition.fold(0, (sum, item) => sum + item.count)}명',
          style: AppText.section,
        ),
        const SizedBox(height: AppSpace.sm),
        GradeLine(composition: meetup.composition, slots: meetup.slots),
        const SizedBox(height: AppSpace.sm),
        // 바로 위의 급수 줄이 같은 내용을 읽어 준다.
        ExcludeSemantics(
          child: Text(
            [
              for (final item in meetup.composition)
                '${item.grade.label} ${item.count}명',
            ].join(' · '),
            style: AppText.body,
          ),
        ),
        const SizedBox(height: AppSpace.xxl),
        const Text('남은 자리', style: AppText.section),
        for (final slot in meetup.slots) ...[
          const SizedBox(height: AppSpace.sm),
          SlotRow(slot: slot, blockedReason: _blockedReason(detail, slot)),
        ],
        const SizedBox(height: AppSpace.xxl),
        Text(
          detail.hostNickname == null
              ? '주최자의 한마디'
              : '주최자 ${detail.hostNickname}의 한마디',
          style: AppText.section,
        ),
        const SizedBox(height: AppSpace.sm),
        Text(
          description.isEmpty ? '남긴 말이 없어요' : description,
          style: AppText.body,
        ),
      ],
    ];
  }
}

/// 내 급수가 드는데 갈 수 없는 구간의 이유. 내가 연 모임에는 적지 않는다.
String? _blockedReason(MeetupDetail detail, MeetupSlot slot) {
  if (!slot.myLevelInRange || slot.forMe) return null;
  if (detail.meetup.status != MeetupStatus.open) return null;
  if (detail.reason == IneligibleReason.host) return null;
  if (slot.seatsLeft == 0) return '자리가 찼어요';
  return detail.reason == IneligibleReason.genderNotMatched
      ? '성별 조건이 맞지 않아요'
      : null;
}

const _noReapply = '모집이 마감돼 다시 신청할 수 없어요';

/// 신청을 시작할 수 있는지. 비회원은 가입한 뒤에 조건을 확인한다.
bool canStartApply(MeetupDetail detail) =>
    detail.meetup.status == MeetupStatus.open &&
    (detail.applicable ||
        detail.reason == IneligibleReason.notLoggedIn ||
        detail.reason == IneligibleReason.profileRequired);

/// 아래 버튼의 글자.
String applyLabel(MeetupDetail detail, Grade? myGrade) {
  final meetup = detail.meetup;
  // 마감된 글은 누가 보든 같은 이유를 보여준다.
  if (meetup.status != MeetupStatus.open) return '모집이 끝났어요';
  final mine = detail.mySlot;
  return switch (detail.reason) {
    null ||
    IneligibleReason.notLoggedIn ||
    IneligibleReason.profileRequired => '신청하기',
    IneligibleReason.noSlotForMyLevel =>
      myGrade == null ? '내 급수는 모집하지 않아요' : '${myGrade.label} 급수는 모집하지 않아요',
    IneligibleReason.genderNotMatched =>
      meetup.gender == GenderCondition.femaleOnly
          ? '여성만 신청할 수 있어요'
          : '남성만 신청할 수 있어요',
    IneligibleReason.slotFull =>
      mine == null ? '자리가 모두 찼어요' : '${mine.label} 자리가 모두 찼어요',
    IneligibleReason.notOpen => '모집이 끝났어요',
    // 내가 연 모임은 `모임 관리`가 나오므로 여기까지 오지 않는다.
    IneligibleReason.host || IneligibleReason.unknown => '지금은 신청할 수 없어요',
  };
}

class _Loading extends StatelessWidget {
  const _Loading();

  @override
  Widget build(BuildContext context) => const PageLayout(
    title: MeetupDetailPage._title,
    children: [AppLoading()],
  );
}
