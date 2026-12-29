import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import 'app_button.dart';

/// 스크롤되는 내용과 아래에 고정된 버튼.
class PageLayout extends StatelessWidget {
  const PageLayout({
    required this.children,
    this.title,
    this.footer,
    this.error,
    this.scrollController,
    this.onBack,
    super.key,
  });

  final String? title;
  final List<Widget> children;
  final Widget? footer;

  /// 특정 항목에 붙일 수 없는 오류. 버튼 바로 위에 보여준다.
  final String? error;
  final ScrollController? scrollController;

  /// 뒤로 버튼의 동작을 바꾼다.
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    final error = this.error;
    final footer = this.footer;
    return Scaffold(
      appBar: AppBar(
        title: title == null ? null : Text(title!),
        leading: onBack == null ? null : BackButton(onPressed: onBack),
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          controller: scrollController,
          padding: const EdgeInsets.fromLTRB(
            AppSpace.xl,
            AppSpace.sm,
            AppSpace.xl,
            AppSpace.xxl,
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: children,
          ),
        ),
      ),
      // 여기에 두어야 토스트가 버튼을 가리지 않고 그 위에 뜬다.
      bottomNavigationBar: error == null && footer == null
          ? null
          : Padding(
              // 키보드가 올라오면 그 위로 옮긴다.
              padding: EdgeInsets.only(
                bottom: MediaQuery.viewInsetsOf(context).bottom,
              ),
              child: SafeArea(
                top: false,
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(
                    AppSpace.xl,
                    0,
                    AppSpace.xl,
                    AppSpace.lg,
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      if (error != null) ErrorText(error),
                      const SizedBox(height: AppSpace.sm),
                      ?footer,
                    ],
                  ),
                ),
              ),
            ),
    );
  }
}

class ErrorText extends StatelessWidget {
  const ErrorText(this.message, {super.key});

  final String message;

  @override
  Widget build(BuildContext context) => Semantics(
    liveRegion: true,
    child: Text(
      message,
      style: AppText.bodySmall.copyWith(color: AppColors.danger),
    ),
  );
}

/// 불러오지 못했을 때 이유와 다시 시도 버튼을 보여준다.
class LoadError extends StatelessWidget {
  const LoadError({required this.message, required this.onRetry, super.key});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      ErrorText(message),
      const SizedBox(height: AppSpace.md),
      AppButton(
        label: '다시 불러오기',
        kind: AppButtonKind.secondary,
        onPressed: onRetry,
      ),
    ],
  );
}
