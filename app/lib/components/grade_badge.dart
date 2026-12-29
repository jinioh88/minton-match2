import 'package:flutter/widgets.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 급수 한 개. 초심은 `초`로 줄여 쓰고 `초심`으로 읽는다.
class GradeBadge extends StatelessWidget {
  const GradeBadge(this.grade, {super.key});

  final Grade grade;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: grade.label,
      excludeSemantics: true,
      child: Container(
        width: AppSize.grade,
        height: AppSize.grade,
        alignment: Alignment.center,
        decoration: BoxDecoration(
          color: grade.background,
          shape: BoxShape.circle,
        ),
        // 원의 크기가 정해져 있어 글자를 키워도 원 안에 맞춘다.
        child: FittedBox(
          fit: BoxFit.scaleDown,
          child: Text(
            grade.short,
            style: AppText.caption.copyWith(color: grade.text),
          ),
        ),
      ),
    );
  }
}
