// tokens.json에서 자동으로 만든 파일. 직접 수정하지 않는다.
import 'package:flutter/widgets.dart';

abstract final class AppColors {
  static const brand = Color(0xFF0B5A3C);
  static const brandDeep = Color(0xFF073D29);
  static const brandSubtle = Color(0xFFEEF7F1);
  static const highlight = Color(0xFFFFE14A);
  static const highlightSubtle = Color(0xFFFFF6BF);
  static const text = Color(0xFF10231B);
  static const textSecondary = Color(0xFF53645C);
  static const textOnBrand = Color(0xFFFFFFFF);
  static const background = Color(0xFFFFFFFF);
  static const surface = Color(0xFFF1F5F2);
  static const divider = Color(0xFFDFE6E2);
  static const control = Color(0xFF75857D);
  static const danger = Color(0xFFB3261E);
  static const dangerSubtle = Color(0xFFFBEAE8);
  static const disabled = Color(0xFFE6EBE8);
  static const disabledText = Color(0xFF5F6D66);
  static const focus = Color(0xFF1F6FFF);
  static const scrim = Color(0xA80A1712);
}

enum Grade {
  beginner('초심', '초', 1, Color(0xFFE4F5EA), Color(0xFF10231B)),
  d('D', 'D', 2, Color(0xFFB5E2C7), Color(0xFF10231B)),
  c('C', 'C', 3, Color(0xFF6CC195), Color(0xFF10231B)),
  b('B', 'B', 4, Color(0xFF1B7049), Color(0xFFFFFFFF)),
  a('A', 'A', 5, Color(0xFF083524), Color(0xFFFFFFFF)),
  s('S', 'S', 6, Color(0xFF0A0D0C), Color(0xFFFFFFFF));

  const Grade(this.label, this.short, this.order, this.background, this.text);
  final String label;
  final String short;
  final int order;
  final Color background;
  final Color text;
}

abstract final class AppSpace {
  static const double xs = 4;
  static const double sm = 8;
  static const double md = 12;
  static const double lg = 16;
  static const double xl = 20;
  static const double xxl = 24;
  static const double xxxl = 32;
}

abstract final class AppRadius {
  static const double sm = 8;
  static const double md = 12;
  static const double lg = 16;
  static const double sheet = 24;
  static const double full = 999;
}

abstract final class AppSize {
  static const double touch = 44;
  static const double input = 48;
  static const double button = 52;
  static const double grade = 34;
  static const double pageMax = 480;
}

abstract final class AppText {
  static const display = TextStyle(fontFamily: 'Pretendard', fontSize: 26, height: 1.25, fontWeight: FontWeight.w800);
  static const title = TextStyle(fontFamily: 'Pretendard', fontSize: 22, height: 1.3, fontWeight: FontWeight.w800);
  static const cardTitle = TextStyle(fontFamily: 'Pretendard', fontSize: 19, height: 1.4, fontWeight: FontWeight.w800);
  static const section = TextStyle(fontFamily: 'Pretendard', fontSize: 16, height: 1.5, fontWeight: FontWeight.w800);
  static const body = TextStyle(fontFamily: 'Pretendard', fontSize: 16, height: 1.5, fontWeight: FontWeight.w400);
  static const button = TextStyle(fontFamily: 'Pretendard', fontSize: 16, height: 1.5, fontWeight: FontWeight.w700);
  static const bodySmall = TextStyle(fontFamily: 'Pretendard', fontSize: 15, height: 1.5, fontWeight: FontWeight.w400);
  static const caption = TextStyle(fontFamily: 'Pretendard', fontSize: 13, height: 1.4, fontWeight: FontWeight.w700);
}
