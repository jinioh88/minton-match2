import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 결과를 잠깐 알린다. 오류나 꼭 읽어야 하는 내용에는 쓰지 않는다.
void showAppToast(BuildContext context, String message) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(
      SnackBar(
        behavior: SnackBarBehavior.floating,
        backgroundColor: AppColors.text,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
        content: Text(
          message,
          style: AppText.bodySmall.copyWith(color: AppColors.textOnBrand),
        ),
      ),
    );
}
