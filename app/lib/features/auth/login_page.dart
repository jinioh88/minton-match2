import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import 'auth_repository.dart';
import 'kakao_login_button.dart';

/// 로그인(A03). 마치면 [from]으로 돌아간다.
class LoginPage extends ConsumerStatefulWidget {
  const LoginPage({required this.from, super.key});

  final String from;

  @override
  ConsumerState<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends ConsumerState<LoginPage> {
  bool _loading = false;
  String? _error;

  Future<void> _login() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final outcome = await ref.read(authRepositoryProvider).loginWithKakao();
      if (!mounted) return;
      switch (outcome) {
        case LoginOutcome.cancelled:
          break;
        case LoginOutcome.signupRequired:
          context.pushReplacement(
            AppRoutes.withFrom(AppRoutes.terms, widget.from),
          );
        case LoginOutcome.profileRequired:
          context.pushReplacement(
            AppRoutes.withFrom(AppRoutes.profileSetup, widget.from),
          );
        case LoginOutcome.member:
          context.go(widget.from);
      }
    } on Object catch (error) {
      debugPrint('카카오 로그인 실패: ${error.runtimeType}');
      if (mounted) {
        setState(
          () => _error = error is RequestException
              ? error.message
              : '카카오 로그인을 마치지 못했어요. 다시 시도해 주세요',
        );
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final lastUsed = ref.read(authRepositoryProvider).lastUsedKakao;
    return PageLayout(
      error: _error,
      footer: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (lastUsed)
            Padding(
              padding: const EdgeInsets.only(bottom: AppSpace.sm),
              child: Text(
                '마지막에 카카오로 로그인했어요',
                textAlign: TextAlign.center,
                style: AppText.bodySmall.copyWith(
                  color: AppColors.textSecondary,
                ),
              ),
            ),
          KakaoLoginButton(loading: _loading, onPressed: _login),
        ],
      ),
      children: const [
        SizedBox(height: AppSpace.xxxl),
        Text('3초 만에 가입하고\n빈자리에 신청하세요', style: AppText.display),
        SizedBox(height: AppSpace.md),
        Text('모임마다 따로 가입하지 않아도 돼요.', style: AppText.body),
      ],
    );
  }
}
