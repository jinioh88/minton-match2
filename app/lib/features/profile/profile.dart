import 'package:minton_design_tokens/tokens.dart';

import '../../core/reference/reference_data.dart';

enum Gender {
  female('FEMALE', '여성'),
  male('MALE', '남성');

  const Gender(this.apiName, this.label);

  factory Gender.fromApi(String name) =>
      values.firstWhere((gender) => gender.apiName == name);

  final String apiName;
  final String label;
}

/// 가입을 마친 회원의 프로필.
class Profile {
  const Profile({
    required this.memberId,
    required this.nickname,
    required this.gender,
    required this.grade,
    required this.areas,
    required this.joinedAt,
    required this.optionalInfoConsented,
    this.careerMonths,
    this.lessonMonths,
    this.introduction,
  });

  factory Profile.fromJson(Map<String, dynamic> json) => Profile(
    memberId: json['memberId'] as int,
    nickname: json['nickname'] as String,
    gender: Gender.fromApi(json['gender'] as String),
    grade: GradeApi.parse(json['skillLevel'] as String),
    areas: [
      for (final area in (json['areas'] as List).cast<Map<String, dynamic>>())
        Area.fromJson(area),
    ],
    joinedAt: DateTime.parse(json['joinedAt'] as String),
    optionalInfoConsented: json['optionalInfoConsent'] != null,
    careerMonths: json['careerMonths'] as int?,
    lessonMonths: json['lessonMonths'] as int?,
    introduction: json['introduction'] as String?,
  );

  final int memberId;
  final String nickname;
  final Gender gender;
  final Grade grade;
  final List<Area> areas;
  final DateTime joinedAt;

  /// 선택 정보(구력, 레슨 기간, 소개)를 적는 데 동의한 기록이 서버에 있는지.
  final bool optionalInfoConsented;
  final int? careerMonths;
  final int? lessonMonths;
  final String? introduction;

  bool get hasEmptyOptional =>
      careerMonths == null || lessonMonths == null || introduction == null;
}

/// 화면에서 고친 값.
class ProfileInput {
  const ProfileInput({
    required this.nickname,
    required this.gender,
    required this.grade,
    required this.areaCodes,
    this.careerMonths,
    this.lessonMonths,
    this.introduction,
  });

  final String nickname;
  final Gender gender;
  final Grade grade;
  final Set<String> areaCodes;
  final int? careerMonths;
  final int? lessonMonths;
  final String? introduction;

  Map<String, dynamic> toCreateJson() => {
    'nickname': nickname,
    'gender': gender.apiName,
    'skillLevel': grade.apiName,
    'areaCodes': areaCodes.toList(),
  };

  /// 바뀐 항목만 담는다. 비운 선택 항목은 `null`로 보내야 지워진다.
  Map<String, dynamic> changesFrom(Profile before) {
    final areasBefore = {for (final area in before.areas) area.code};
    return {
      if (nickname != before.nickname) 'nickname': nickname,
      if (gender != before.gender) 'gender': gender.apiName,
      if (grade != before.grade) 'skillLevel': grade.apiName,
      if (areaCodes.length != areasBefore.length ||
          !areaCodes.containsAll(areasBefore))
        'areaCodes': areaCodes.toList(),
      if (careerMonths != before.careerMonths) 'careerMonths': careerMonths,
      if (lessonMonths != before.lessonMonths) 'lessonMonths': lessonMonths,
      if (introduction != before.introduction) 'introduction': introduction,
    };
  }
}

/// 선택 정보를 새로 적거나 고치는지. 지우기만 할 때는 동의가 필요 없다.
bool writesOptionalInfo(Map<String, dynamic> changes) => [
  'careerMonths',
  'lessonMonths',
  'introduction',
].any((name) => changes[name] != null);

const maxAreas = 3;
const maxIntroductionLength = 300;
const maxNicknameLength = 12;
const _maxMonths = 720;

final _nicknamePattern = RegExp(r'^[가-힣ㄱ-ㅎㅏ-ㅣa-zA-Z0-9]+$');

/// 닉네임 형식이 틀렸으면 이유를 돌려준다.
String? validateNickname(String nickname) {
  if (nickname.isEmpty) return '닉네임을 적어 주세요';
  if (!_nicknamePattern.hasMatch(nickname)) {
    return '한글, 영문, 숫자만 쓸 수 있어요';
  }
  if (nickname.length < 2 || nickname.length > maxNicknameLength) {
    return '닉네임은 2~$maxNicknameLength자로 적어 주세요';
  }
  return null;
}

/// 년과 개월 입력을 합친다. 둘 다 비었으면 `months`가 `null`이다.
({int? months, String? error}) parsePeriod(String years, String months) {
  if (years.isEmpty && months.isEmpty) return (months: null, error: null);
  final y = years.isEmpty ? 0 : int.tryParse(years);
  final m = months.isEmpty ? 0 : int.tryParse(months);
  if (y == null || m == null) return (months: null, error: '숫자로 적어 주세요');
  if (m > 11) return (months: null, error: '개월은 0~11로 적어 주세요');
  final total = y * 12 + m;
  if (total > _maxMonths) {
    return (months: null, error: '${_maxMonths ~/ 12}년까지 적을 수 있어요');
  }
  return (months: total, error: null);
}

String formatPeriod(int months) {
  final years = months ~/ 12;
  final rest = months % 12;
  if (years == 0) return '$rest개월';
  return rest == 0 ? '$years년' : '$years년 $rest개월';
}
