import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 앱을 쓰는 중에 온 푸시를 화면 위쪽에 보여준다.
class AppNoticeBanner extends StatelessWidget {
  const AppNoticeBanner({
    required this.title,
    required this.body,
    required this.onOpen,
    required this.onClose,
    super.key,
  });

  final String title;
  final String body;
  final VoidCallback onOpen;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) => Semantics(
    container: true,
    explicitChildNodes: true,
    child: Material(
      color: AppColors.background,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(AppRadius.lg),
        side: const BorderSide(color: AppColors.control),
      ),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(
          AppSpace.lg,
          AppSpace.md,
          AppSpace.sm,
          AppSpace.sm,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // 글자를 아주 크게 키워도 버튼은 화면 안에 남는다.
            Flexible(
              child: SingleChildScrollView(
                child: MergeSemantics(
                  child: Semantics(
                    liveRegion: true,
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        if (title.isNotEmpty)
                          Text(title, style: AppText.section),
                        if (body.isNotEmpty) Text(body, style: AppText.body),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            Wrap(
              alignment: WrapAlignment.end,
              children: [
                _Action('닫기', AppColors.textSecondary, onClose),
                _Action('보기', AppColors.brandStrong, onOpen),
              ],
            ),
          ],
        ),
      ),
    ),
  );
}

class _Action extends StatelessWidget {
  const _Action(this.label, this.color, this.onTap);

  final String label;
  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => TextButton(
    onPressed: onTap,
    style: TextButton.styleFrom(
      foregroundColor: color,
      minimumSize: const Size(AppSize.touch, AppSize.touch),
      textStyle: AppText.section,
    ),
    child: Text(label),
  );
}
