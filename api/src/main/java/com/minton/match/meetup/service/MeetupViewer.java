package com.minton.match.meetup.service;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.member.domain.Member;

/**
 * 모집 글을 보는 사람.
 *
 * <p>비회원과 프로필을 끝내지 않은 회원은 {@link #anonymous()}다(D27). 응답에서 주최자가 빠지고, 내 자리 표시와 정렬도 달라진다.
 */
public record MeetupViewer(Long memberId, SkillLevel skillLevel, Gender gender) {

    private static final MeetupViewer ANONYMOUS = new MeetupViewer(null, null, null);

    public static MeetupViewer anonymous() {
        return ANONYMOUS;
    }

    public static MeetupViewer of(Member member) {
        return new MeetupViewer(member.id(), member.skillLevel(), member.gender());
    }

    /** 가입을 마쳐 급수까지 가진 회원인지. 내 자리를 가리려면 급수가 있어야 한다. */
    public boolean hasSkillLevel() {
        return memberId != null && skillLevel != null;
    }

    public boolean isLoggedIn() {
        return memberId != null;
    }

    /** 이 사람이 받아들여지는 성별 조건. 성별이 없으면 {@code null}이다. */
    public GenderCondition acceptableGenderCondition() {
        if (gender == null) {
            return null;
        }
        return gender == Gender.MALE ? GenderCondition.MALE_ONLY : GenderCondition.FEMALE_ONLY;
    }
}
