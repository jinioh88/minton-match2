package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.service.MeetupViewer;
import java.util.Optional;

/**
 * 신청할 수 있는지와 그 이유.
 *
 * <p><b>신청 버튼을 보일지 판단하는 데만 쓴다.</b> 신청 자체는 S07이다. 자리가 없거나 조건이 맞지 않으면 화면이 버튼 대신 이유를 보여준다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeetupEligibilityResponse(boolean applicable, Reason reason) {

    /** 신청할 수 없는 이유. */
    public enum Reason {
        /** 비회원이다. 가입으로 안내한다 */
        NOT_LOGGED_IN,
        /** 프로필을 끝내지 않았다 */
        PROFILE_REQUIRED,
        /** 내가 올린 글이다 */
        HOST,
        /** 내 급수가 드는 구간이 없다 */
        NO_SLOT_FOR_MY_LEVEL,
        /** 성별 조건이 맞지 않는다 */
        GENDER_NOT_MATCHED,
        /** 내 급수 구간의 자리가 찼다 */
        SLOT_FULL,
        /** 마감되거나 취소된 글이다 */
        NOT_OPEN
    }

    public static MeetupEligibilityResponse of(Meetup meetup, MeetupViewer viewer, boolean profileRequired) {
        Reason reason = reasonFor(meetup, viewer, profileRequired);
        return new MeetupEligibilityResponse(reason == null, reason);
    }

    /**
     * 먼저 걸리는 이유 하나만 돌려준다. 신청할 수 있으면 {@code null}이다.
     *
     * <p>순서가 곧 화면의 안내 순서다. 마감된 글이면 급수를 따질 것도 없고, 비회원에게는 가입을 먼저 안내한다.
     */
    private static Reason reasonFor(Meetup meetup, MeetupViewer viewer, boolean profileRequired) {
        if (!meetup.status().isOpen()) {
            return Reason.NOT_OPEN;
        }
        if (profileRequired) {
            return Reason.PROFILE_REQUIRED;
        }
        if (!viewer.isLoggedIn()) {
            return Reason.NOT_LOGGED_IN;
        }
        if (meetup.isHostedBy(viewer.memberId())) {
            return Reason.HOST;
        }
        if (!viewer.hasSkillLevel()) {
            return Reason.PROFILE_REQUIRED;
        }
        if (!meetup.genderCondition().matches(viewer.gender())) {
            return Reason.GENDER_NOT_MATCHED;
        }
        Optional<MeetupSlot> slot = meetup.slotFor(viewer.skillLevel());
        if (slot.isEmpty()) {
            return Reason.NO_SLOT_FOR_MY_LEVEL;
        }
        return slot.get().seatsLeft() > 0 ? null : Reason.SLOT_FULL;
    }
}
