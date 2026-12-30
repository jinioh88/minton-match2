package com.minton.match.meetup.domain;

import com.minton.match.common.domain.Gender;

/**
 * 성별 조건 (B1, D24).
 *
 * <p>성별마다 인원을 나누는 것(남 2, 여 2)은 넣지 않는다. 구간이 급수와 성별 두 축으로 늘어나고, 어느 문서에도 그런 요구가 없다.
 */
public enum GenderCondition {
    ANY,
    MALE_ONLY,
    FEMALE_ONLY;

    /** 이 성별이 조건에 맞는지. 성별을 아직 입력하지 않았으면 맞지 않는 것으로 본다. */
    public boolean matches(Gender gender) {
        return switch (this) {
            case ANY -> true;
            case MALE_ONLY -> gender == Gender.MALE;
            case FEMALE_ONLY -> gender == Gender.FEMALE;
        };
    }
}
