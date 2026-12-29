import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_chip.dart';
import '../../components/app_text_field.dart';
import '../../components/grade_badge.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/reference/reference_data.dart';
import 'nickname_checker.dart';
import 'profile.dart';

class NicknameField extends StatelessWidget {
  const NicknameField({
    required this.controller,
    required this.checker,
    super.key,
  });

  final TextEditingController controller;
  final NicknameChecker checker;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: checker,
    builder: (context, _) => AppTextField(
      label: '닉네임',
      controller: controller,
      maxLength: maxNicknameLength,
      error: checker.error,
      helper: checker.available
          ? '쓸 수 있는 닉네임이에요'
          : '한글, 영문, 숫자로 2~$maxNicknameLength자',
      onChanged: checker.onChanged,
    ),
  );
}

class GenderPicker extends StatelessWidget {
  const GenderPicker({
    required this.selected,
    required this.onSelected,
    super.key,
  });

  final Gender? selected;
  final ValueChanged<Gender> onSelected;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      const Text('성별', style: AppText.section),
      const SizedBox(height: AppSpace.sm),
      Wrap(
        spacing: AppSpace.sm,
        runSpacing: AppSpace.sm,
        children: [
          for (final gender in Gender.values)
            AppChip(
              label: gender.label,
              selected: gender == selected,
              onTap: () => onSelected(gender),
            ),
        ],
      ),
    ],
  );
}

/// 급수를 설명과 함께 고른다. 안내 문구는 `docs/product/03-skill-levels.md`를 따른다.
class GradePicker extends ConsumerWidget {
  const GradePicker({
    required this.selected,
    required this.onSelected,
    super.key,
  });

  final Grade? selected;
  final ValueChanged<Grade> onSelected;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final secondary = AppText.bodySmall.copyWith(
      color: AppColors.textSecondary,
    );
    return switch (ref.watch(gradesProvider)) {
      AsyncData(:final value) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('대회 이력을 기준으로 골라 주세요.', style: secondary),
          for (final info in value)
            Padding(
              padding: const EdgeInsets.only(top: AppSpace.sm),
              child: _GradeOption(
                info: info,
                selected: info.grade == selected,
                onTap: () => onSelected(info.grade),
              ),
            ),
          const SizedBox(height: AppSpace.md),
          Text('급수는 나중에 바꿀 수 있고, 바꾼 날짜는 주최자에게 보여요.', style: secondary),
        ],
      ),
      AsyncError(:final error) => LoadError(
        message: errorMessage(error),
        onRetry: () => ref.invalidate(gradesProvider),
      ),
      _ => const _Loading(),
    };
  }
}

class _GradeOption extends StatelessWidget {
  const _GradeOption({
    required this.info,
    required this.selected,
    required this.onTap,
  });

  final GradeInfo info;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final radius = BorderRadius.circular(AppRadius.md);
    return Semantics(
      button: true,
      selected: selected,
      child: Material(
        color: selected ? AppColors.brandSubtle : AppColors.background,
        shape: RoundedRectangleBorder(
          borderRadius: radius,
          side: BorderSide(
            color: selected ? AppColors.brandStrong : AppColors.divider,
            width: 2,
          ),
        ),
        child: InkWell(
          onTap: onTap,
          borderRadius: radius,
          child: Padding(
            padding: const EdgeInsets.all(AppSpace.md),
            child: Row(
              children: [
                ExcludeSemantics(child: GradeBadge(info.grade)),
                const SizedBox(width: AppSpace.md),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(info.grade.label, style: AppText.section),
                      Text(
                        info.description,
                        style: AppText.bodySmall.copyWith(
                          color: AppColors.textSecondary,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// 동네를 [maxAreas]곳까지 고른다.
class AreaPicker extends ConsumerWidget {
  const AreaPicker({
    required this.selected,
    required this.onChanged,
    super.key,
  });

  final Set<String> selected;
  final ValueChanged<Set<String>> onChanged;

  void _toggle(String code) {
    final next = {...selected};
    if (!next.remove(code)) {
      if (next.length >= maxAreas) return;
      next.add(code);
    }
    onChanged(next);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return switch (ref.watch(areasProvider)) {
      AsyncData(:final value) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Semantics(
            liveRegion: true,
            child: Text(
              selected.length >= maxAreas
                  ? '$maxAreas곳을 모두 골랐어요. 바꾸려면 고른 동네를 눌러 빼 주세요.'
                  : '$maxAreas곳까지 고를 수 있어요. (${selected.length}/$maxAreas)',
              style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
            ),
          ),
          for (final sido in {for (final area in value) area.sido}) ...[
            const SizedBox(height: AppSpace.lg),
            Text(sido, style: AppText.section),
            const SizedBox(height: AppSpace.sm),
            Wrap(
              spacing: AppSpace.sm,
              runSpacing: AppSpace.sm,
              children: [
                for (final area in value)
                  if (area.sido == sido)
                    AppChip(
                      label: area.name,
                      selected: selected.contains(area.code),
                      onTap: () => _toggle(area.code),
                    ),
              ],
            ),
          ],
        ],
      ),
      AsyncError(:final error) => LoadError(
        message: errorMessage(error),
        onRetry: () => ref.invalidate(areasProvider),
      ),
      _ => const _Loading(),
    };
  }
}

class _Loading extends StatelessWidget {
  const _Loading();

  @override
  Widget build(BuildContext context) => const Padding(
    padding: EdgeInsets.all(AppSpace.xxxl),
    child: Center(child: CircularProgressIndicator(semanticsLabel: '불러오는 중')),
  );
}
