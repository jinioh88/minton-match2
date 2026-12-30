import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 지금 시각. 테스트에서 고정한다.
final clockProvider = Provider<DateTime Function()>((ref) => DateTime.now);

const _offset = Duration(hours: 9);
const _weekdays = ['월', '화', '수', '목', '금', '토', '일'];

/// 한국의 달력과 시계가 가리키는 값. 기기의 시간대에 영향받지 않도록 UTC 형태로 담는다.
/// 서버에 보낼 때는 [fromKorea]로 되돌린다.
DateTime toKorea(DateTime instant) => instant.toUtc().add(_offset);

DateTime fromKorea(DateTime korea) => korea.subtract(_offset);

/// 시각을 뺀 날짜.
DateTime dayOf(DateTime korea) =>
    DateTime.utc(korea.year, korea.month, korea.day);

String _two(int value) => value.toString().padLeft(2, '0');

String weekdayLabel(DateTime day) => _weekdays[day.weekday - 1];

/// API에 보내는 날짜. `2026-12-30`
String apiDate(DateTime day) =>
    '${day.year}-${_two(day.month)}-${_two(day.day)}';

/// API에 보내는 시각. `2026-12-30T05:00:00Z`
String apiInstant(DateTime korea) {
  final utc = fromKorea(korea);
  return '${apiDate(utc)}T${clockLabel(utc)}:00Z';
}

/// `14:00`
String clockLabel(DateTime time) => '${_two(time.hour)}:${_two(time.minute)}';

/// `12/30`
String shortDate(DateTime day) => '${_two(day.month)}/${_two(day.day)}';

/// `수 12/30 14:00~17:00`. 자정을 넘기면 끝에 `다음 날`을 붙인다.
String periodLabel(DateTime start, DateTime end) {
  final nextDay = dayOf(end).isAfter(dayOf(start)) ? '다음 날 ' : '';
  return '${weekdayLabel(start)} ${shortDate(start)} '
      '${clockLabel(start)}~$nextDay${clockLabel(end)}';
}
