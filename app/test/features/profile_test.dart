import 'package:flutter_test/flutter_test.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:minton_match/core/reference/reference_data.dart';
import 'package:minton_match/features/profile/profile.dart';

import '../support/fake_api.dart';

void main() {
  test('급수의 API 이름이 명세와 같다', () {
    expect(Grade.values.map((grade) => grade.apiName), [
      'BEGINNER',
      'D',
      'C',
      'B',
      'A',
      'S',
    ]);
    for (final grade in Grade.values) {
      expect(GradeApi.parse(grade.apiName), grade);
    }
  });

  test('동네 이름에 시를 붙인다', () {
    final areas = Profile.fromJson(profileJson()).areas;
    expect(areas.map((area) => area.label), ['은평구', '고양시 덕양구']);
  });

  test('닉네임 규칙', () {
    for (final nickname in ['콕콕', 'abc123', 'ㅋㅋ', '가나다라마바사아자차카타']) {
      expect(validateNickname(nickname), isNull, reason: nickname);
    }
    for (final nickname in ['', '콕', '콕 콕', '콕!', '가나다라마바사아자차카타파']) {
      expect(validateNickname(nickname), isNotNull, reason: nickname);
    }
  });

  test('년과 개월을 개월 수로 바꾼다', () {
    expect(parsePeriod('', '').months, isNull);
    expect(parsePeriod('', '').error, isNull);
    expect(parsePeriod('0', '').months, 0);
    expect(parsePeriod('1', '6').months, 18);
    expect(parsePeriod('', '7').months, 7);
    expect(parsePeriod('60', '0').months, 720);
    expect(parsePeriod('60', '1').error, isNotNull);
    expect(parsePeriod('1', '12').error, isNotNull);
    expect(formatPeriod(18), '1년 6개월');
    expect(formatPeriod(24), '2년');
    expect(formatPeriod(7), '7개월');
  });

  group('수정할 때', () {
    final before = Profile.fromJson(
      profileJson({'careerMonths': 18, 'introduction': '반가워요'}),
    );
    ProfileInput input({
      Set<String> areaCodes = const {'41281', '11380'},
      int? careerMonths = 18,
      String? introduction = '반가워요',
      Grade grade = Grade.c,
    }) => ProfileInput(
      nickname: '셔틀콕',
      gender: Gender.female,
      grade: grade,
      areaCodes: areaCodes,
      careerMonths: careerMonths,
      introduction: introduction,
    );

    test('바뀐 것이 없으면 아무것도 보내지 않는다', () {
      expect(input().changesFrom(before), isEmpty);
    });

    test('바뀐 항목만 보낸다', () {
      expect(input(grade: Grade.s).changesFrom(before), {'skillLevel': 'S'});
      expect(input(areaCodes: {'11380'}).changesFrom(before), {
        'areaCodes': ['11380'],
      });
    });

    test('비운 선택 항목은 null로 보낸다', () {
      final changes = input(
        careerMonths: null,
        introduction: null,
      ).changesFrom(before);
      expect(changes, {'careerMonths': null, 'introduction': null});
    });
  });
}
