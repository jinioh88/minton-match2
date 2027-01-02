package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.domain.RemovalReason;
import com.minton.match.meetup.service.MeetupView;
import java.time.Instant;

/**
 * 주최자가 보는 참가자 (A11).
 *
 * <p>이번 범위에서는 <b>주최자만</b> 본다 (D46). 참가자끼리 서로를 보는 것은 S30이다.
 *
 * <p>{@code includeCanceled=true}로 부르면 <b>취소한 사람과 내보낸 사람이 함께</b> 들어간다. {@code status}로 가른다
 * (app R10 ④).
 *
 * @param skillLevel 참가할 때의 급수. 나중에 급수를 바꿔도 지난 구성이 달라지지 않는다 (D51)
 * @param removalReason 내보낸 이유. <b>{@code REMOVED_BY_HOST}일 때만</b> 들어간다 (N4)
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
        boolean lateCancellation,
        RemovalReason removalReason) {

    public static ParticipantResponse of(Participant participant, MeetupView view) {
        return new ParticipantResponse(
                participant.id(),
                participant.status(),
                participant.member().nickname(),
                participant.skillLevel(),
                MeetupSlotResponse.ofCounts(view, participant.slot()),
                participant.joinedAt(),
                participant.endedAt(),
                participant.lateCancellation(),
                participant.removalReason());
    }
}
