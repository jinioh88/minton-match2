import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/app_text_field.dart';
import '../../components/app_toast.dart';
import '../../components/grade_badge.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/korea_time.dart';
import '../auth/member_gate.dart';
import '../profile/profile_repository.dart';
import '../push/push_guide_page.dart';
import '../push/push_registration.dart';
import 'meetup.dart';
import 'meetup_action.dart';
import 'meetup_repository.dart';
import 'participation.dart';
import 'participation_repository.dart';

/// 신청을 시작한다. 회원이 아니면 가입으로 보내고, 마치면 보던 글로 돌아온다.
void startApply(BuildContext context, WidgetRef ref, int meetupId) {
  final back = AppRoutes.meetup(meetupId);
  context.push(switch (ref.read(sessionStatusProvider)) {
    SessionStatus.member => AppRoutes.apply(meetupId),
    SessionStatus.guest => AppRoutes.withFrom(AppRoutes.login, back),
    SessionStatus.profileRequired => AppRoutes.withFrom(
      AppRoutes.profileSetup,
      back,
    ),
  });
}

/// 신청하기(A07).
class ApplyPage extends ConsumerStatefulWidget {
  const ApplyPage({required this.id, super.key});

  final int id;

  @override
  ConsumerState<ApplyPage> createState() => _ApplyPageState();
}

class _ApplyPageState extends ConsumerState<ApplyPage> with MeetupAction {
  static const _title = '신청하기';

  final _message = TextEditingController();

  @override
  void dispose() {
    _message.dispose();
    super.dispose();
  }

  Future<void> _send() async {
    FocusScope.of(context).unfocus();
    final sent = await act(
      'apply',
      widget.id,
      send: () => ref
          .read(participationRepositoryProvider)
          .apply(widget.id, _message.text.trim()),
      failTitle: '신청하지 못했어요',
      doneCodes: const {'ALREADY_APPLIED', 'ALREADY_PARTICIPATING'},
    );
    if (!mounted || actionError != null) return;
    if (sent) showAppToast(context, '신청을 보냈어요');
    if (sent && ref.read(pushProvider.notifier).takeGuide()) {
      context.pushReplacement(PushGuideReason.applied.route);
    } else {
      context.pop();
    }
  }

  @override
  Widget build(BuildContext context) {
    final detail = ref.watch(meetupDetailProvider(widget.id));
    final grade = ref.watch(sessionStatusProvider) == SessionStatus.member
        ? ref.watch(myProfileProvider).value?.grade
        : null;
    return MemberGate(
      title: _title,
      from: AppRoutes.meetup(widget.id),
      child: switch (detail) {
        AsyncValue(:final value?) => PageLayout(
          title: _title,
          error: actionError,
          footer: AppButton(
            label: '신청 보내기',
            loading: acting != null,
            onPressed: _send,
          ),
          children: _content(value, grade),
        ),
        AsyncError(:final error) => PageLayout(
          title: _title,
          children: [
            LoadError(
              message: errorMessage(error),
              onRetry: () => ref.invalidate(meetupDetailProvider(widget.id)),
            ),
          ],
        ),
        _ => const PageLayout(title: _title, children: [AppLoading()]),
      },
    );
  }

  List<Widget> _content(MeetupDetail detail, Grade? grade) {
    final meetup = detail.meetup;
    final slot = detail.mySlot;
    final conflict = detail.conflict;
    final soon =
        meetup.start.difference(toKorea(ref.read(clockProvider)())) <=
        lateCancellationWindow;
    final secondary = AppText.bodySmall.copyWith(
      color: AppColors.textSecondary,
    );
    return [
      Text(meetup.period, style: AppText.display),
      const SizedBox(height: AppSpace.xs),
      Text(meetup.location, style: AppText.body),
      const SizedBox(height: AppSpace.lg),
      if (slot != null)
        MergeSemantics(
          child: Container(
            padding: const EdgeInsets.all(AppSpace.md),
            decoration: BoxDecoration(
              color: AppColors.highlightSubtle,
              borderRadius: BorderRadius.circular(AppRadius.md),
            ),
            child: Row(
              children: [
                Expanded(
                  child: Text.rich(
                    TextSpan(
                      children: [
                        TextSpan(text: slot.label, style: AppText.section),
                        const TextSpan(text: ' 자리에 신청해요'),
                      ],
                    ),
                    style: AppText.body,
                  ),
                ),
                if (grade != null) ...[
                  const SizedBox(width: AppSpace.sm),
                  GradeBadge(grade),
                ],
              ],
            ),
          ),
        ),
      const SizedBox(height: AppSpace.xl),
      AppTextField(
        label: '주최자에게 한마디 (선택)',
        controller: _message,
        enabled: acting == null,
        maxLength: maxApplicationMessageLength,
        maxLines: 4,
        hint: '예: 시작한 지 3개월 됐어요. 잘 부탁드려요!',
      ),
      const SizedBox(height: AppSpace.sm),
      Text('승인 전에는 자유롭게 취소할 수 있어요', style: secondary),
      if (soon) Text('승인된 뒤 취소하면 늦은 취소로 기록돼요', style: secondary),
      if (conflict != null) ...[
        const SizedBox(height: AppSpace.xl),
        Text(conflict.message, style: AppText.section),
        if (conflict.meetupId case final other?) ...[
          const SizedBox(height: AppSpace.sm),
          AppButton(
            label: '그 모임 보기',
            kind: AppButtonKind.secondary,
            onPressed: () => context.push(AppRoutes.meetup(other)),
          ),
        ],
      ],
    ];
  }
}
