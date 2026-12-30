package com.minton.match.meetup.web.dto;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.service.MeetupViewer;

/**
 * 주최자 (D27).
 *
 * <p>가입을 마친 회원에게만 나간다. 비회원과 프로필을 끝내지 않은 회원의 응답에는 이 항목이 아예 없다(B5, L8). 프로필 전체를 여는 것은 S30이다.
 */
public record MeetupHostResponse(String nickname, SkillLevel skillLevel, boolean isMe) {

    /** 보여줄 수 없는 사람에게는 {@code null}. */
    public static MeetupHostResponse of(Meetup meetup, MeetupViewer viewer) {
        if (!viewer.isLoggedIn()) {
            return null;
        }
        return new MeetupHostResponse(
                meetup.host().nickname(), meetup.hostSkillLevel(), meetup.isHostedBy(viewer.memberId()));
    }
}
