package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.service.MeetupView;
import java.time.Instant;

/**
 * 주최자가 보는 참가자 (A11).
 *
 * <p>이번 범위에서는 <b>주최자만</b> 본다 (D46). 참가자끼리 서로를 보는 것은 S30이다.
 *
 * @param skillLevel 참가할 때의 급수. 나중에 급수를 바꿔도 지난 구성이 달라지지 않는다 (D51)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ParticipantResponse(
        Long participantId,
        ParticipationStatus status,
        String nickname,
        SkillLevel skillLevel,
        MeetupSlotResponse slot,
        Instant joinedAt,
        Instant endedAt,
        boolean lateCancellation) {

    public static ParticipantResponse of(Participant participant, MeetupView view) {
        return new ParticipantResponse(
                participant.id(),
                participant.status(),
                participant.member().nickname(),
                participant.skillLevel(),
                MeetupSlotResponse.ofCounts(view, participant.slot()),
                participant.joinedAt(),
                participant.endedAt(),
                participant.lateCancellation());
    }
}
