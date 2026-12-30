import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../core/api/api_exception.dart';
import '../core/reference/reference_data.dart';
import 'app_chip.dart';
import 'page_layout.dart';

/// 고를 수 있는 동네를 시별로 나눠 보여준다.
class AreaChips extends ConsumerWidget {
  const AreaChips({required this.selected, required this.onTap, super.key});

  final Set<String> selected;
  final ValueChanged<Area> onTap;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return switch (ref.watch(areasProvider)) {
      AsyncData(:final value) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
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
                      onTap: () => onTap(area),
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
      _ => const AppLoading(),
    };
  }
}
