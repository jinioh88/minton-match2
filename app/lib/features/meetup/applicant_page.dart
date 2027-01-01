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
import '../auth/member_gate.dart';
import '../profile/profile.dart';
import 'applicant_summary.dart';
import 'meetup.dart';
import 'meetup_action.dart';
import 'participation.dart';
import 'participation_repository.dart';
import 'slot_row.dart';

/// 신청자 정보(A12). 주최자가 승인하거나 거절한다.
class ApplicantPage extends ConsumerStatefulWidget {
  const ApplicantPage({
    required this.meetupId,
    required this.applicationId,
    super.key,
  });

  final int meetupId;
  final int applicationId;

  @override
  ConsumerState<ApplicantPage> createState() => _ApplicantPageState();
}

class _ApplicantPageState extends ConsumerState<ApplicantPage>
    with MeetupAction {
  static const _title = '신청자';

  Future<void> _approve(Applicant applicant) => _decide(
    'approve',
    failTitle: '승인하지 못했어요',
    done: '${applicant.nickname} 님을 승인했어요',
    send: () => ref
        .read(participationRepositoryProvider)
        .approve(applicant.applicationId),
    // 신청자가 취소했을 때도 같은 오류가 와서, 정말 승인됐는지 확인한다.
    doneCodes: const {'APPLICATION_NOT_PENDING'},
    confirmDone: () => ref
        .read(participationRepositoryProvider)
        .isApproved(widget.meetupId, applicant.applicationId),
  );

  Future<void> _reject(Applicant applicant) async {
    final confirmed = await showConfirmSheet(
      context,
      title: '이 신청을 거절할까요?',
      message:
          '되돌릴 수 없고, 상대는 이 모임에 다시 신청할 수 없어요. '
          '상대에게는 "이번에는 함께하지 못해요"라고 보여요',
      confirmLabel: '거절하기',
    );
    if (!confirmed || !mounted) return;
    await _decide(
      'reject',
      failTitle: '거절하지 못했어요',
      done: '신청을 거절했어요',
      send: () => ref
          .read(participationRepositoryProvider)
          .reject(applicant.applicationId),
    );
  }

  Future<void> _decide(
    String name, {
    required String failTitle,
    required String done,
    required Future<void> Function() send,
    Set<String> doneCodes = const {},
    Future<bool> Function()? confirmDone,
  }) async {
    final decided = await act(
      name,
      widget.meetupId,
      send: send,
      failTitle: failTitle,
      doneCodes: doneCodes,
      confirmDone: confirmDone,
    );
    if (!mounted || actionError != null) return;
    if (decided) showAppToast(context, done);
    context.pop();
  }

  @override
  Widget build(BuildContext context) {
    final provider = meetupManagementProvider(widget.meetupId);
    final management = ref.watch(provider);
    return MemberGate(
      title: _title,
      from: AppRoutes.myMeetups,
      child: switch (management) {
        AsyncValue(:final value?) => _page(
          value.applicants
              .where((item) => item.applicationId == widget.applicationId)
              .firstOrNull,
          value.detail.meetup.slots,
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

  Widget _page(Applicant? applicant, List<MeetupSlot> slots) {
    if (applicant == null) {
      return const PageLayout(
        title: _title,
        children: [
          EmptyState(title: '확인할 신청이 아니에요', message: '이미 취소됐거나 처리한 신청이에요'),
        ],
      );
    }
    final slot = slots.where((slot) => slot.id == applicant.slotId).firstOrNull;
    final full = slot?.seatsLeft == 0;
    return PageLayout(
      title: _title,
      error: actionError,
      footer: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (full) ...[
            Text(
              '${slot!.label} 자리가 모두 찼어요. 자리가 나면 승인할 수 있어요',
              style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
              textAlign: TextAlign.center,
            ),
            const SizedBox(height: AppSpace.sm),
          ],
          Row(
            children: [
              Expanded(
                child: AppButton(
                  label: '거절',
                  kind: AppButtonKind.danger,
                  loading: acting == 'reject',
                  onPressed: acting == null ? () => _reject(applicant) : null,
                ),
              ),
              const SizedBox(width: AppSpace.sm),
              Expanded(
                child: AppButton(
                  label: '승인',
                  loading: acting == 'approve',
                  onPressed: acting == null && !full
                      ? () => _approve(applicant)
                      : null,
                ),
              ),
            ],
          ),
        ],
      ),
      children: _content(applicant, slot),
    );
  }

  static List<Widget> _content(Applicant applicant, MeetupSlot? slot) {
    final secondary = AppText.bodySmall.copyWith(
      color: AppColors.textSecondary,
    );
    final changedAt = applicant.gradeChangedAt;
    final message = applicant.message?.trim() ?? '';
    final introduction = applicant.introduction?.trim() ?? '';
    final joinedAt = applicant.joinedAt;
    return [
      ApplicantSummary(applicant: applicant),
      if (changedAt != null ||
          applicant.appliedGrade != applicant.currentGrade) ...[
        const SizedBox(height: AppSpace.md),
        if (applicant.appliedGrade != applicant.currentGrade)
          Text(
            '신청할 때 ${applicant.appliedGrade.label} · '
            '지금 ${applicant.currentGrade.label}',
            style: AppText.section,
          ),
        if (changedAt != null)
          Text(
            '급수를 ${changedAt.year}년 ${changedAt.month}월 '
            '${changedAt.day}일에 바꿨어요',
            style: secondary,
          ),
      ],
      const SizedBox(height: AppSpace.xxl),
      const Text('한마디', style: AppText.section),
      const SizedBox(height: AppSpace.xs),
      Text(message.isEmpty ? '남긴 말이 없어요' : message, style: AppText.body),
      for (final (label, text) in [
        if (applicant.careerMonths case final months?)
          ('구력', formatPeriod(months)),
        if (applicant.lessonMonths case final months?)
          ('레슨 기간', formatPeriod(months)),
        if (introduction.isNotEmpty) ('소개', introduction),
      ]) ...[
        const SizedBox(height: AppSpace.lg),
        Text(label, style: AppText.section),
        const SizedBox(height: AppSpace.xs),
        Text(text, style: AppText.body),
      ],
      const SizedBox(height: AppSpace.lg),
      Text('${joinedAt.year}년 ${joinedAt.month}월에 가입했어요', style: secondary),
      if (slot != null) ...[
        const SizedBox(height: AppSpace.xxl),
        const Text('신청한 구간', style: AppText.section),
        const SizedBox(height: AppSpace.sm),
        SlotRow(slot: slot),
      ],
    ];
  }
}
