import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import 'app_button.dart';

/// 아래에서 올라오는 창. 바깥을 누르거나 뒤로 가면 닫히고 `null`을 돌려준다.
Future<T?> showAppBottomSheet<T>(
  BuildContext context, {
  required String title,
  required WidgetBuilder builder,
  WidgetBuilder? footerBuilder,
}) {
  return showModalBottomSheet<T>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    useRootNavigator: true,
    backgroundColor: AppColors.background,
    barrierColor: AppColors.scrim,
    // 내용이 길어도 바깥을 눌러 닫을 자리를 남긴다.
    constraints: BoxConstraints(
      maxHeight: MediaQuery.sizeOf(context).height * 0.85,
    ),
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(
        top: Radius.circular(AppRadius.sheet),
      ),
    ),
    builder: (context) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(
          AppSpace.xl,
          AppSpace.xxl,
          AppSpace.xl,
          AppSpace.lg,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Semantics(header: true, child: Text(title, style: AppText.title)),
            const SizedBox(height: AppSpace.md),
            Flexible(child: SingleChildScrollView(child: builder(context))),
            if (footerBuilder != null) ...[
              const SizedBox(height: AppSpace.lg),
              footerBuilder(context),
            ],
          ],
        ),
      ),
    ),
  );
}

/// 되돌릴 수 없는 일을 확인받는다. 실행을 골랐을 때만 `true`다.
Future<bool> showConfirmSheet(
  BuildContext context, {
  required String title,
  required String message,
  required String confirmLabel,
  String cancelLabel = '그대로 두기',
  AppButtonKind confirmKind = AppButtonKind.danger,
}) async {
  final confirmed = await showAppBottomSheet<bool>(
    context,
    title: title,
    builder: (_) => Text(message, style: AppText.body),
    footerBuilder: (context) => Row(
      children: [
        Expanded(
          child: AppButton(
            label: cancelLabel,
            kind: AppButtonKind.secondary,
            onPressed: () => Navigator.pop(context, false),
          ),
        ),
        const SizedBox(width: AppSpace.sm),
        Expanded(
          child: AppButton(
            label: confirmLabel,
            kind: confirmKind,
            onPressed: () => Navigator.pop(context, true),
          ),
        ),
      ],
    ),
  );
  return confirmed ?? false;
}

/// 꼭 읽어야 하는 내용을 알린다. 버튼을 눌러 닫았을 때만 `true`다.
Future<bool> showNoticeSheet(
  BuildContext context, {
  required String title,
  required String message,
  String buttonLabel = '확인했어요',
}) async {
  final confirmed = await showAppBottomSheet<bool>(
    context,
    title: title,
    builder: (_) => Text(message, style: AppText.body),
    footerBuilder: (context) => AppButton(
      label: buttonLabel,
      onPressed: () => Navigator.pop(context, true),
    ),
  );
  return confirmed ?? false;
}
