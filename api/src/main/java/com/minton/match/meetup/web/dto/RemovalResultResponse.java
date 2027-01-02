package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.domain.RemovalReason;
import com.minton.match.meetup.service.ParticipationService;

/**
 * 참가자를 내보낸 결과 (C11).
 *
 * @param status 늘 {@code REMOVED_BY_HOST}다
 * @param seatsLeft 자리가 다시 열린 뒤 그 구간의 남은 자리
 */
public record RemovalResultResponse(
        Long participantId, ParticipationStatus status, RemovalReason reason, int seatsLeft) {

    public static RemovalResultResponse of(ParticipationService.RemovalResult result) {
        return new RemovalResultResponse(
                result.participant().id(),
                result.participant().status(),
                result.participant().removalReason(),
                result.seatsLeft());
    }
}
