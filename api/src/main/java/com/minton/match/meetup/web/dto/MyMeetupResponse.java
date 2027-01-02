package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.service.MyMeetupRole;
import com.minton.match.meetup.service.MyMeetupService;
import com.minton.match.meetup.service.MeetupViewer;
import java.util.List;

/**
 * 내 모임 한 건 (S12, A10).
 *
 * <p>모집 글 카드에 내 역할과 상태를 더한 것이다. 기록이 여럿이면 가장 최근 것만 담는다 (D38).
 *
 * @param pendingApplicationCount 승인할 신청 수. 주최자일 때만 들어간다
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MyMeetupResponse(
        MeetupCardResponse meetup,
        List<MyMeetupRole> roles,
        MyApplicationResponse myApplication,
        MyParticipationResponse myParticipation,
        Integer pendingApplicationCount) {

    public static MyMeetupResponse of(MyMeetupService.Item item, MeetupViewer viewer) {
        return new MyMeetupResponse(
                MeetupCardResponse.of(item.view(), viewer),
                item.roles(),
                MyApplicationResponse.of(item.application(), item.participation(), item.view()),
                MyParticipationResponse.of(item.participation(), item.view()),
                item.pendingApplicationCount());
    }
}
