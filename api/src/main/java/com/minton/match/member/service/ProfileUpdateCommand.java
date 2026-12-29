package com.minton.match.member.service;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import java.util.List;

/**
 * 프로필 수정. 보낸 항목만 바꾼다.
 *
 * <p>선택 항목은 {@code null}을 보내 지울 수 있어야 하므로, "보내지 않음"과 "null로 지움"을 구분한다. 그래서 각 항목을 {@code
 * java.util.Optional}이 아닌 "들어왔는지" 표시와 함께 받는다.
 *
 * @param nickname 보내지 않으면 {@code null}
 * @param gender 보내지 않으면 {@code null}
 * @param skillLevel 보내지 않으면 {@code null}
 * @param areaCodes 보내지 않으면 {@code null}. 보내면 1~3곳
 * @param careerMonths 들어왔으면 값(지우려면 안쪽이 {@code null})
 * @param lessonMonths 들어왔으면 값(지우려면 안쪽이 {@code null})
 * @param introduction 들어왔으면 값(지우려면 안쪽이 {@code null})
 * @param optionalInfoConsentVersion 선택 정보에 동의한 안내문의 시행일. 보내지 않으면 {@code null}
 */
public record ProfileUpdateCommand(
        String nickname,
        Gender gender,
        SkillLevel skillLevel,
        List<String> areaCodes,
        Optional<Integer> careerMonths,
        Optional<Integer> lessonMonths,
        Optional<String> introduction,
        String optionalInfoConsentVersion) {

    /** 보냈는지와 값을 함께 담는다. {@code java.util.Optional}은 안쪽 {@code null}을 담지 못해 직접 만든다. */
    public record Optional<T>(T value) {

        public static <T> Optional<T> of(T value) {
            return new Optional<>(value);
        }
    }
}
