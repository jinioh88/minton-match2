import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/app_toast.dart';
import '../../components/grade_badge.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/korea_time.dart';
import '../../core/push/push_service.dart';
import '../auth/auth_repository.dart';
import '../auth/member_gate.dart';
import '../profile/profile.dart';
import '../profile/profile_repository.dart';
import '../push/push_guide_page.dart';
import '../push/push_registration.dart';

/// 내 정보(A19). 설정 화면(A21)이 생길 때까지 로그아웃도 여기 둔다.
class MePage extends StatelessWidget {
  const MePage({super.key});

  @override
  Widget build(BuildContext context) =>
      const MemberGate(title: '내 정보', from: AppRoutes.me, child: _MyProfile());
}

class _MyProfile extends ConsumerStatefulWidget {
  const _MyProfile();

  @override
  ConsumerState<_MyProfile> createState() => _MyProfileState();
}

class _MyProfileState extends ConsumerState<_MyProfile> {
  bool _loggingOut = false;
  String? _error;

  Future<void> _logout() async {
    final confirmed = await showConfirmSheet(
      context,
      title: '로그아웃할까요?',
      message: '다른 기기에서도 30분 안에 로그아웃돼요.',
      confirmLabel: '로그아웃하기',
    );
    if (!confirmed || !mounted) return;
    setState(() {
      _loggingOut = true;
      _error = null;
    });
    final messenger = context;
    try {
      await ref.read(authRepositoryProvider).logout();
      if (messenger.mounted) showAppToast(messenger, '로그아웃했어요');
    } on Object catch (error) {
      if (mounted) setState(() => _error = errorMessage(error));
    } finally {
      if (mounted) setState(() => _loggingOut = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return PageLayout(
      title: '내 정보',
      error: _error,
      children: [
        ...switch (ref.watch(myProfileProvider)) {
          AsyncValue(:final value?) => _profile(value),
          AsyncError(:final error) => [
            LoadError(
              message: errorMessage(error),
              onRetry: () => ref.invalidate(myProfileProvider),
            ),
          ],
          _ => const [AppLoading()],
        },
        const SizedBox(height: AppSpace.md),
        AppButton(
          label: '로그아웃',
          kind: AppButtonKind.secondary,
          loading: _loggingOut,
          onPressed: _logout,
        ),
      ],
    );
  }

  /// 알림의 상태. 종류별로 끄는 화면(A20)이 생길 때까지 전체만 켜고 끈다.
  List<Widget> _notice() {
    final push = ref.watch(pushProvider);
    if (push == PushPermission.unavailable) return const [];
    return [
      const SizedBox(height: AppSpace.xl),
      _Item('알림', push.off ? '꺼져 있어요. 결과는 내 모임에서 볼 수 있어요' : '켜져 있어요'),
      AppButton(
        label: push.off ? '알림 받기' : '기기 설정 열기',
        kind: AppButtonKind.secondary,
        onPressed: push.off
            ? () => context.push(PushGuideReason.me.route)
            : ref.read(pushProvider.notifier).openSettings,
      ),
    ];
  }

  List<Widget> _profile(Profile profile) {
    final joined = toKorea(profile.joinedAt);
    return [
      Row(
        children: [
          ExcludeSemantics(child: GradeBadge(profile.grade)),
          const SizedBox(width: AppSpace.md),
          Expanded(child: Text(profile.nickname, style: AppText.display)),
        ],
      ),
      const SizedBox(height: AppSpace.lg),
      _Item('급수', '${profile.grade.label} (자가 신고)'),
      _Item('성별', profile.gender.label),
      _Item('선호 동네', profile.areas.map((area) => area.label).join(', ')),
      if (profile.careerMonths case final months?)
        _Item('구력', formatPeriod(months)),
      if (profile.lessonMonths case final months?)
        _Item('레슨 기간', months == 0 ? '받은 적 없음' : formatPeriod(months)),
      if (profile.introduction case final introduction?)
        _Item('소개', introduction),
      _Item('가입', '${joined.year}년 ${joined.month}월'),
      const SizedBox(height: AppSpace.lg),
      AppButton(
        label: profile.hasEmptyOptional ? '프로필 더 채우기' : '프로필 수정',
        onPressed: () => context.push(AppRoutes.profileEdit),
      ),
      ..._notice(),
    ];
  }
}

class _Item extends StatelessWidget {
  const _Item(this.label, this.value);

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => MergeSemantics(
    child: Padding(
      padding: const EdgeInsets.only(bottom: AppSpace.md),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
          ),
          Text(value, style: AppText.body),
        ],
      ),
    ),
  );
}
