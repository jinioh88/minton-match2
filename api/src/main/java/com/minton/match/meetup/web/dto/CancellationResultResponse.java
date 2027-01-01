package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.service.ParticipationService;

/**
 * 참가를 취소한 결과 (S10).
 *
 * @param lateCancellation 늦은 취소로 기록됐는지 (P4). 신청을 제한하지는 않는다
 * @param seatsLeft 자리가 다시 열린 뒤 그 구간의 남은 자리
 */
public record CancellationResultResponse(
        Long participantId, ParticipationStatus status, boolean lateCancellation, int seatsLeft) {

    public static CancellationResultResponse of(ParticipationService.Result result) {
        return new CancellationResultResponse(
                result.participant().id(),
                result.participant().status(),
                result.lateCancellation(),
                result.seatsLeft());
    }
}
