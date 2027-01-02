package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.domain.RemovalReason;
import com.minton.match.meetup.service.MeetupView;
import java.time.Instant;

/**
 * 내 참가 (S10).
 *
 * @param lateCancellationFrom 이 시각부터 취소하면 늦은 취소로 기록된다 (P4). 화면은 <b>취소하기 전에</b> 안내해야 한다 (D48)
 * @param lateCancellationExempt {@code true}면 <b>{@code lateCancellationFrom}이 지났어도 늦은 취소로 기록되지 않는다</b>
 *     (N3, N10). 일시나 장소가 내가 신청한 뒤에 바뀌었을 때 참이다. 참가비만 바뀐 것은 해당하지 않고,
 *     원래대로 돌아오면 다시 거짓이다(N15). <b>두 값을 함께 읽는 규칙은 하나다 — 이 값이 참이면
 *     {@code lateCancellationFrom}은 보지 않는다.</b>
 * @param removalReason 주최자가 고른 내보낸 이유 (N4). <b>{@code REMOVED_BY_HOST}일 때만</b> 들어간다.
 *     주최자가 보는 참가자 목록과 같은 값을 본인도 받는다 (web R9 ③)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MyParticipationResponse(
        Long participantId,
        ParticipationStatus status,
        MeetupSlotResponse slot,
        Instant joinedAt,
        Instant endedAt,
        boolean lateCancellation,
        Instant lateCancellationFrom,
        boolean lateCancellationExempt,
        RemovalReason removalReason) {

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
                participant.lateCancellationFrom(),
                participant.lateCancellationExempt(),
                participant.removalReason());
    }
}
