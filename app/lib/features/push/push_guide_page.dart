import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/app_toast.dart';
import '../../components/page_layout.dart';
import '../../core/auth/session.dart';
import '../../core/push/push_service.dart';
import '../profile/profile_repository.dart';
import 'push_registration.dart';

/// 왜 알림을 안내하는지. 제목이 달라진다.
enum PushGuideReason {
  applied('신청 결과를 알려 드릴까요?'),
  hosted('신청이 오면 알려 드릴까요?'),
  seat('빈자리가 나면 알려 드릴까요?'),
  me('알림을 받을까요?');

  const PushGuideReason(this.title);

  static PushGuideReason parse(String? name) =>
      values.where((reason) => reason.name == name).firstOrNull ?? me;

  final String title;

  String get route => AppRoutes.pushGuide(name);
}

/// 알림 권한 안내(A06). 기기의 권한 창을 띄우기 전에 무엇을 알리는지 보여준다.
class PushGuidePage extends ConsumerStatefulWidget {
  const PushGuidePage({required this.reason, super.key});

  final PushGuideReason reason;

  @override
  ConsumerState<PushGuidePage> createState() => _PushGuidePageState();
}

class _PushGuidePageState extends ConsumerState<PushGuidePage> {
  bool _asking = false;
  bool _closed = false;

  @override
  void initState() {
    super.initState();
    // 가입하고 왔더니 이미 허용돼 있으면 묻지 않는다.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !ref.read(pushProvider).off) _close();
    });
  }

  void _close([String? message]) {
    if (_closed) return;
    _closed = true;
    if (message != null) showAppToast(context, message);
    context.pop();
  }

  Future<void> _ask() async {
    setState(() => _asking = true);
    final answer = await ref.read(pushProvider.notifier).ask();
    if (!mounted) return;
    setState(() => _asking = false);
    if (answer.off) _close('내 정보에서 다시 켤 수 있어요');
  }

  @override
  Widget build(BuildContext context) {
    // 기기 설정에서 켜고 돌아와도 여기로 온다.
    ref.listen(pushProvider, (_, next) {
      if (next == PushPermission.granted) _close('알림을 켰어요');
    });
    final blocked = ref.watch(pushProvider) == PushPermission.blocked;
    final grade = ref.watch(sessionStatusProvider) == SessionStatus.member
        ? ref.watch(myProfileProvider).value?.grade
        : null;
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _close();
      },
      child: PageLayout(
        onBack: _close,
        footer: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            AppButton(
              label: blocked ? '기기 설정 열기' : '알림 받기',
              loading: _asking,
              onPressed: blocked
                  ? ref.read(pushProvider.notifier).openSettings
                  : _ask,
            ),
            const SizedBox(height: AppSpace.sm),
            AppButton(
              label: '나중에',
              kind: AppButtonKind.secondary,
              onPressed: _close,
            ),
          ],
        ),
        children: [
          Semantics(
            header: true,
            child: Text(widget.reason.title, style: AppText.display),
          ),
          const SizedBox(height: AppSpace.xl),
          for (final text in [
            '신청이 오거나, 승인되거나 거절됐을 때',
            '모임의 일시나 장소가 바뀌거나 취소됐을 때',
            '모임 전날 저녁',
            '내 급수${grade == null ? '' : '(${grade.label})'}와 '
                '선호 동네에 빈자리가 났을 때',
          ])
            Padding(
              padding: const EdgeInsets.only(bottom: AppSpace.md),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Icon(Icons.check, color: AppColors.brandStrong),
                  const SizedBox(width: AppSpace.sm),
                  Expanded(child: Text(text, style: AppText.body)),
                ],
              ),
            ),
          const SizedBox(height: AppSpace.sm),
          Text(
            '기기 설정에서 언제든 끌 수 있어요',
            style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
          ),
        ],
      ),
    );
  }
}
