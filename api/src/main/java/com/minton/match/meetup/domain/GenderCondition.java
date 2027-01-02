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

    /**
     * 이 조건에 맞는 성별들. <b>조회에 쓴다.</b>
     *
     * <p>조회에서 조건 자체를 값으로 넘겨 비교하면({@code :genderCondition = ANY}) Hibernate가 그 값의 형을
     * 알아내지 못한다. 맞는 성별을 여기서 풀어 {@code m.gender in :genders}로 넘기면 비교 대상이 엔티티의
     * 항목이라 형이 분명하다 (2027-01-02에 빈자리 알림 테스트가 잡음).
     */
    public java.util.List<Gender> allowedGenders() {
        return switch (this) {
            case ANY -> java.util.List.of(Gender.values());
            case MALE_ONLY -> java.util.List.of(Gender.MALE);
            case FEMALE_ONLY -> java.util.List.of(Gender.FEMALE);
        };
    }

    /** 이 성별이 조건에 맞는지. 성별을 아직 입력하지 않았으면 맞지 않는 것으로 본다. */
    public boolean matches(Gender gender) {
        return switch (this) {
            case ANY -> true;
            case MALE_ONLY -> gender == Gender.MALE;
            case FEMALE_ONLY -> gender == Gender.FEMALE;
        };
    }
}
