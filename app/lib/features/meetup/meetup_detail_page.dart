import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/empty_state.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../profile/profile_repository.dart';
import 'grade_line.dart';
import 'meetup.dart';
import 'meetup_repository.dart';
import 'slot_row.dart';

/// 모집 글 상세(A02).
class MeetupDetailPage extends ConsumerWidget {
  const MeetupDetailPage({required this.id, super.key});

  static const _title = '모집 글';

  final int id;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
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
        footer: value.meetup.status == MeetupStatus.canceled
            ? _otherMeetups(context)
            // 신청(S07)이 생기면 신청할 수 있을 때의 동작을 넣는다.
            : AppButton(label: applyLabel(value, myGrade), onPressed: null),
        children: _content(value),
      ),
      _ => const _Loading(),
    };
  }

  static Widget _otherMeetups(BuildContext context) =>
      AppButton(label: '다른 모임 보기', onPressed: () => context.go(AppRoutes.find));

  static List<Widget> _content(MeetupDetail detail) {
    final meetup = detail.meetup;
    final canceled = meetup.status == MeetupStatus.canceled;
    final description = detail.description?.trim() ?? '';
    return [
      if (canceled) ...[
        Semantics(
          header: true,
          child: const Text('취소된 모임이에요', style: AppText.display),
        ),
        const SizedBox(height: AppSpace.md),
      ],
      Text(
        meetup.period,
        style: canceled ? AppText.cardTitle : AppText.display,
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

/// 아래 버튼의 글자.
String applyLabel(MeetupDetail detail, Grade? myGrade) {
  final meetup = detail.meetup;
  // 마감된 글은 누가 보든 같은 이유를 보여준다.
  if (meetup.status != MeetupStatus.open) return '모집이 끝났어요';
  final mine = meetup.slots.where((slot) => slot.myLevelInRange).firstOrNull;
  return switch (detail.reason) {
    null ||
    IneligibleReason.notLoggedIn ||
    IneligibleReason.profileRequired => '신청은 준비 중이에요',
    IneligibleReason.host => '내가 연 모임이에요',
    IneligibleReason.noSlotForMyLevel =>
      myGrade == null ? '내 급수는 모집하지 않아요' : '${myGrade.label} 급수는 모집하지 않아요',
    IneligibleReason.genderNotMatched =>
      meetup.gender == GenderCondition.femaleOnly
          ? '여성만 신청할 수 있어요'
          : '남성만 신청할 수 있어요',
    IneligibleReason.slotFull =>
      mine == null ? '자리가 모두 찼어요' : '${mine.label} 자리가 모두 찼어요',
    IneligibleReason.notOpen => '모집이 끝났어요',
    IneligibleReason.unknown => '지금은 신청할 수 없어요',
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
