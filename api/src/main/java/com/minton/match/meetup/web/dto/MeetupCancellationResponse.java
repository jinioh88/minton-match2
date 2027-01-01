package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.service.MeetupService;

/**
 * 모집 글을 취소한 결과 (S11). 몇 명에게 영향이 갔는지 보여준다.
 *
 * @param canceledApplicationCount 기다리고 있다가 함께 취소된 신청 수
 * @param canceledParticipantCount 함께 취소된 참가 수
 */
public record MeetupCancellationResponse(
        Long meetupId, MeetupStatus status, int canceledApplicationCount, int canceledParticipantCount) {

    public static MeetupCancellationResponse of(MeetupService.CancellationResult result) {
        return new MeetupCancellationResponse(
                result.meetup().id(),
                result.meetup().status(),
                result.canceledApplicationCount(),
                result.canceledParticipantCount());
    }
}
