import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../api/api_client.dart';

/// 급수의 API 이름. 화면의 색과 글자는 디자인 값 [Grade]를 쓴다.
extension GradeApi on Grade {
  String get apiName => this == Grade.beginner ? 'BEGINNER' : label;

  static Grade parse(String name) =>
      Grade.values.firstWhere((grade) => grade.apiName == name);
}

class GradeInfo {
  const GradeInfo({required this.grade, required this.description});

  final Grade grade;
  final String description;
}

class Area {
  const Area({required this.code, required this.name, required this.sido});

  factory Area.fromJson(Map<String, dynamic> json) => Area(
    code: json['code'] as String,
    name: json['name'] as String,
    sido: json['sido'] as String,
  );

  final String code;
  final String name;
  final String sido;

  /// `강남구`, `고양시 덕양구`처럼 어느 시인지 알 수 있는 이름.
  String get label {
    final city = sido.split(' ').skip(1).join(' ');
    return city.isEmpty ? name : '$city $name';
  }
}

/// 낮은 급수부터.
final gradesProvider = FutureProvider<List<GradeInfo>>((ref) async {
  final json = await ref
      .watch(apiClientProvider)
      .request('GET', '/api/v1/skill-levels', authorized: false);
  return [
    for (final item in (json! as List).cast<Map<String, dynamic>>())
      GradeInfo(
        grade: GradeApi.parse(item['level'] as String),
        description: item['description'] as String,
      ),
  ];
});

final areasProvider = FutureProvider<List<Area>>((ref) async {
  final json = await ref
      .watch(apiClientProvider)
      .request('GET', '/api/v1/areas', authorized: false);
  return [
    for (final group in (json! as List).cast<Map<String, dynamic>>())
      for (final area in (group['areas'] as List).cast<Map<String, dynamic>>())
        Area(
          code: area['code'] as String,
          name: area['name'] as String,
          sido: group['sido'] as String,
        ),
  ];
});
