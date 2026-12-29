import 'package:flutter_svg/flutter_svg.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 카카오 디자인 가이드를 따르는 버튼이라 우리 디자인 값의 색을 쓰지 않는다.
/// https://developers.kakao.com/docs/ko/kakaologin/design-guide (2026-12-29 확인)
class KakaoLoginButton extends StatelessWidget {
  const KakaoLoginButton({
    required this.onPressed,
    this.loading = false,
    super.key,
  });

  static const _container = Color(0xFFFEE500);
  static const _symbol = Color(0xFF000000);
  static const _label = Color(0xD9000000);
  static const _radius = 12.0;

  final VoidCallback onPressed;
  final bool loading;

  @override
  Widget build(BuildContext context) {
    return FilledButton(
      onPressed: loading ? null : onPressed,
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(AppSize.button),
        backgroundColor: _container,
        disabledBackgroundColor: _container,
        foregroundColor: _label,
        disabledForegroundColor: _label,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(_radius),
        ),
      ),
      child: loading
          ? const SizedBox.square(
              dimension: AppSpace.xxl,
              child: CircularProgressIndicator(
                strokeWidth: AppSpace.xs / 2,
                color: _symbol,
                semanticsLabel: '카카오 로그인 처리 중',
              ),
            )
          : Row(
              children: [
                SvgPicture.asset(
                  'assets/images/icon_talk_login.svg',
                  package: 'kakao_flutter_sdk_user',
                  width: AppSpace.xxl,
                  height: AppSpace.xxl,
                  colorFilter: const ColorFilter.mode(_symbol, BlendMode.srcIn),
                ),
                const Expanded(
                  child: Text(
                    '카카오 로그인',
                    textAlign: TextAlign.center,
                    style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
                  ),
                ),
                const SizedBox(width: AppSpace.xxl),
              ],
            ),
    );
  }
}
