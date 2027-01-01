package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.service.MeetupView;
import java.time.Instant;

/**
 * 내 참가 (S10).
 *
 * @param lateCancellationFrom 이 시각부터 취소하면 늦은 취소로 기록된다 (P4). 화면은 <b>취소하기 전에</b> 안내해야 한다 (D48)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MyParticipationResponse(
        Long participantId,
        ParticipationStatus status,
        MeetupSlotResponse slot,
        Instant joinedAt,
        Instant endedAt,
        boolean lateCancellation,
        Instant lateCancellationFrom) {

    /** 참가한 적이 없으면 {@code null}. */
    public static MyParticipationResponse of(Participant participant, MeetupView view) {
        if (participant == null) {
            return null;
        }
        return new MyParticipationResponse(
                participant.id(),
                participant.status(),
                MeetupSlotResponse.ofCounts(view, participant.slot()),
                participant.joinedAt(),
                participant.endedAt(),
                participant.lateCancellation(),
                participant.lateCancellationFrom());
    }
}
