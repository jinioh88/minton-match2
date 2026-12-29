import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 이름표가 늘 보이는 입력창. 오류는 바로 아래에 적는다.
class AppTextField extends StatelessWidget {
  const AppTextField({
    required this.label,
    required this.controller,
    this.error,
    this.helper,
    this.hint,
    this.suffix,
    this.enabled = true,
    this.maxLength,
    this.maxLines = 1,
    this.keyboardType,
    this.inputFormatters,
    this.textInputAction,
    this.onChanged,
    super.key,
  });

  final String label;
  final TextEditingController controller;
  final String? error;
  final String? helper;
  final String? hint;
  final String? suffix;
  final bool enabled;
  final int? maxLength;
  final int maxLines;
  final TextInputType? keyboardType;
  final List<TextInputFormatter>? inputFormatters;
  final TextInputAction? textInputAction;
  final ValueChanged<String>? onChanged;

  @override
  Widget build(BuildContext context) {
    OutlineInputBorder border(Color color, [double width = 1]) =>
        OutlineInputBorder(
          borderRadius: BorderRadius.circular(AppRadius.md),
          borderSide: BorderSide(color: color, width: width),
        );
    final error = this.error;
    final helper = this.helper;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // 이름표는 입력창의 이름으로 읽히므로 따로 읽지 않는다.
        ExcludeSemantics(child: Text(label, style: AppText.section)),
        const SizedBox(height: AppSpace.sm),
        Semantics(
          label: label,
          child: TextField(
            controller: controller,
            enabled: enabled,
            maxLength: maxLength,
            maxLines: maxLines,
            keyboardType: keyboardType,
            inputFormatters: inputFormatters,
            textInputAction: textInputAction,
            onChanged: onChanged,
            style: AppText.body.copyWith(
              color: enabled ? AppColors.text : AppColors.disabledText,
            ),
            decoration: InputDecoration(
              hintText: hint,
              hintStyle: AppText.body.copyWith(color: AppColors.textSecondary),
              suffixText: suffix,
              filled: !enabled,
              fillColor: AppColors.disabled,
              constraints: const BoxConstraints(minHeight: AppSize.input),
              contentPadding: const EdgeInsets.all(AppSpace.md),
              enabledBorder: border(
                error == null ? AppColors.control : AppColors.danger,
              ),
              focusedBorder: border(
                error == null ? AppColors.brandStrong : AppColors.danger,
                2,
              ),
              disabledBorder: border(AppColors.divider),
            ),
          ),
        ),
        if (error != null)
          Padding(
            padding: const EdgeInsets.only(top: AppSpace.xs),
            child: Semantics(
              liveRegion: true,
              child: Text(
                error,
                style: AppText.bodySmall.copyWith(color: AppColors.danger),
              ),
            ),
          )
        else if (helper != null)
          Padding(
            padding: const EdgeInsets.only(top: AppSpace.xs),
            child: Text(
              helper,
              style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
            ),
          ),
      ],
    );
  }
}
