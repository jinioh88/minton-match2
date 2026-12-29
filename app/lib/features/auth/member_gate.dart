import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../core/auth/session.dart';

/// 회원에게만 [child]를 보여준다. 아니면 가입이나 프로필 입력으로 안내한다.
class MemberGate extends ConsumerWidget {
  const MemberGate({
    required this.title,
    required this.from,
    required this.child,
    super.key,
  });

  final String title;

  /// 가입을 마치고 돌아올 화면.
  final String from;
  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final (heading, message, button, route) = switch (ref.watch(
      sessionStatusProvider,
    )) {
      SessionStatus.member => (null, '', '', ''),
      SessionStatus.guest => (
        '가입하면 쓸 수 있어요',
        '모집 글은 가입하지 않아도 볼 수 있어요. 신청하거나 모임을 열 때만 가입이 필요해요.',
        '가입하고 시작하기',
        AppRoutes.login,
      ),
      SessionStatus.profileRequired => (
        '프로필을 마저 입력해 주세요',
        '닉네임, 급수, 동네를 고르면 가입이 끝나요.',
        '이어서 입력하기',
        AppRoutes.profileSetup,
      ),
    };
    if (heading == null) return child;

    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(AppSpace.xl),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(heading, style: AppText.display),
            const SizedBox(height: AppSpace.sm),
            Text(message, style: AppText.body),
            const SizedBox(height: AppSpace.xxl),
            AppButton(
              label: button,
              onPressed: () => context.push(AppRoutes.withFrom(route, from)),
            ),
          ],
        ),
      ),
    );
  }
}
