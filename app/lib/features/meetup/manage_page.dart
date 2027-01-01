import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/app_tag.dart';
import '../../components/app_toast.dart';
import '../../components/grade_badge.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/korea_time.dart';
import '../auth/member_gate.dart';
import 'grade_line.dart';
import 'meetup.dart';
import 'meetup_action.dart';
import 'participation.dart';
import 'participation_repository.dart';

/// 모임 관리(A11). 주최자가 신청과 참가자를 보고, 마감하거나 취소한다.
class ManagePage extends ConsumerStatefulWidget {
  const ManagePage({required this.id, this.fromDetail = false, super.key});

  final int id;

  /// 상세에서 열었으면 `모집 글 보기`는 그 상세로 돌아간다.
  final bool fromDetail;

  @override
  ConsumerState<ManagePage> createState() => _ManagePageState();
}

class _ManagePageState extends ConsumerState<ManagePage> with MeetupAction {
  static const _title = '모임 관리';

  Future<void> _close() async {
    final confirmed = await showConfirmSheet(
      context,
      title: '모집을 마감할까요?',
      message:
          '새 신청을 더 받지 않고, 다시 모집할 수 없어요. '
          '이미 받은 신청은 모임이 시작되기 전까지 승인할 수 있어요',
      confirmLabel: '마감하기',
    );
    if (!confirmed || !mounted) return;
    final closed = await act(
      'close',
      widget.id,
      send: () => ref.read(participationRepositoryProvider).close(widget.id),
      failTitle: '마감하지 못했어요',
      doneCodes: const {'MEETUP_NOT_OPEN'},
    );
    if (closed && mounted) showAppToast(context, '모집을 마감했어요');
  }

  Future<void> _cancel(int applicants, int participants) async {
    final affected = [
      if (applicants > 0) '기다리는 신청 $applicants건',
      if (participants > 0) '참가자 $participants명',
    ].join('과 ');
    final confirmed = await showConfirmSheet(
      context,
      title: '모임을 취소할까요?',
      message: affected.isEmpty
          ? '되돌릴 수 없어요'
          : '되돌릴 수 없어요. $affected도 함께 취소되고, '
                '상대의 내 모임에 취소된 모임으로 표시돼요',
      confirmLabel: '모임 취소하기',
    );
    if (!confirmed || !mounted) return;
    final canceled = await act(
      'cancel',
      widget.id,
      send: () => ref.read(participationRepositoryProvider).cancel(widget.id),
      failTitle: '취소하지 못했어요',
      doneCodes: const {'MEETUP_ALREADY_CANCELED'},
    );
    if (canceled && mounted) showAppToast(context, '모임을 취소했어요');
  }

  void _openDetail() {
    if (widget.fromDetail) {
      context.pop();
    } else {
      context.push(AppRoutes.meetup(widget.id, fromManage: true));
    }
  }

  @override
  Widget build(BuildContext context) {
    final provider = meetupManagementProvider(widget.id);
    final management = ref.watch(provider);
    return MemberGate(
      title: _title,
      from: AppRoutes.myMeetups,
      child: switch (management) {
        AsyncValue(:final value?) when !management.isReloading => PageLayout(
          title: _title,
          error: actionError,
          onRefresh: () async {
            ref.invalidate(provider);
            try {
              await ref.read(provider.future);
            } on Object {
              // 이유는 화면에 나온다.
            }
          },
          children: _content(value),
        ),
        AsyncError(:final error) => PageLayout(
          title: _title,
          children: [
            LoadError(
              message: errorMessage(error),
              onRetry: () => ref.invalidate(provider),
            ),
          ],
        ),
        _ => const PageLayout(title: _title, children: [AppLoading()]),
      },
    );
  }

  List<Widget> _content(MeetupManagement management) {
    final meetup = management.detail.meetup;
    final applicants = management.applicants;
    final joined = [
      for (final item in management.participants)
        if (item.status == ParticipationStatus.joined) item,
    ];
    final left = [
      for (final item in management.participants)
        if (item.status == ParticipationStatus.canceled) item,
    ];
    final canceled = meetup.status == MeetupStatus.canceled;
    final started = !toKorea(ref.read(clockProvider)()).isBefore(meetup.start);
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
      if (!canceled) ...[
        const SizedBox(height: AppSpace.md),
        GradeLine(composition: meetup.composition, slots: meetup.slots),
        const SizedBox(height: AppSpace.sm),
        Text(
          [
            for (final slot in meetup.slots)
              '${slot.label} ${slot.capacity - slot.seatsLeft}/'
                  '${slot.capacity}명',
          ].join(' · '),
          style: AppText.body,
        ),
      ],
      const SizedBox(height: AppSpace.lg),
      AppButton(
        label: '모집 글 보기',
        kind: AppButtonKind.secondary,
        onPressed: _openDetail,
      ),
      if (!canceled) ...[
        _Section('확인할 신청 ${applicants.length}건'),
        if (applicants.isEmpty)
          Text(
            '아직 확인할 신청이 없어요',
            style: AppText.body.copyWith(color: AppColors.textSecondary),
          ),
        for (final applicant in applicants)
          _Person(
            grade: applicant.appliedGrade,
            name: applicant.nickname,
            tag: applicant.firstTime ? '첫 참여' : null,
            note: applicant.firstTime
                ? null
                : '참여 ${applicant.participationCount}회 · '
                      '노쇼 ${applicant.noShowCount}회',
            onTap: () => context.push(
              AppRoutes.applicant(widget.id, applicant.applicationId),
            ),
          ),
        _Section('참가자 ${joined.length}명'),
        if (joined.isEmpty)
          Text(
            '아직 참가자가 없어요',
            style: AppText.body.copyWith(color: AppColors.textSecondary),
          ),
        for (final person in joined)
          _Person(grade: person.grade, name: person.nickname),
        if (left.isNotEmpty) ...[
          _Section('취소한 사람 ${left.length}명'),
          for (final person in left)
            _Person(
              grade: person.grade,
              name: person.nickname,
              note: person.lateCancellation ? '늦은 취소' : null,
            ),
        ],
      ],
      if (!canceled && !started) ...[
        const SizedBox(height: AppSpace.xxxl),
        if (meetup.status == MeetupStatus.open) ...[
          AppButton(
            label: '모집 마감하기',
            kind: AppButtonKind.secondary,
            loading: acting == 'close',
            onPressed: acting == null ? _close : null,
          ),
          const SizedBox(height: AppSpace.sm),
        ],
        AppButton(
          label: '모임 취소하기',
          kind: AppButtonKind.danger,
          loading: acting == 'cancel',
          onPressed: acting == null
              ? () => _cancel(applicants.length, joined.length)
              : null,
        ),
      ],
    ];
  }
}

class _Section extends StatelessWidget {
  const _Section(this.title);

  final String title;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: AppSpace.xxl, bottom: AppSpace.sm),
    child: Semantics(header: true, child: Text(title, style: AppText.section)),
  );
}

class _Person extends StatelessWidget {
  const _Person({
    required this.grade,
    required this.name,
    this.tag,
    this.note,
    this.onTap,
  });

  final Grade grade;
  final String name;
  final String? tag;
  final String? note;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => MergeSemantics(
    child: Semantics(
      button: onTap != null,
      child: InkWell(
        onTap: onTap,
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: AppSize.touch),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: AppSpace.sm),
            child: Row(
              children: [
                GradeBadge(grade),
                const SizedBox(width: AppSpace.md),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(name, style: AppText.button),
                      if (note case final note?)
                        Text(
                          note,
                          style: AppText.bodySmall.copyWith(
                            color: AppColors.textSecondary,
                          ),
                        ),
                      if (tag case final tag?) AppTag(tag),
                    ],
                  ),
                ),
                if (onTap != null)
                  const Icon(
                    Icons.chevron_right,
                    color: AppColors.textSecondary,
                  ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}
