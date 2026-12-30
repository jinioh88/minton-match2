package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.service.MeetupViewer;

/**
 * 급수 구간 하나의 현재 상태.
 *
 * @param forMe 이 구간에 내 자리가 있는지. 급수뿐 아니라 자리와 성별 조건까지 본다(D23)
 * @param myLevelInRange 내 급수가 구간에 들기만 하는지. {@code forMe}가 거짓인 이유를 화면이 설명할 수 있게 함께 준다
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeetupSlotResponse(
        Long slotId,
        SkillLevel minSkillLevel,
        SkillLevel maxSkillLevel,
        String label,
        int capacity,
        int takenCount,
        int seatsLeft,
        Boolean forMe,
        Boolean myLevelInRange) {

    public static MeetupSlotResponse of(Meetup meetup, MeetupSlot slot, MeetupViewer viewer) {
        Boolean myLevelInRange = viewer.hasSkillLevel() ? slot.covers(viewer.skillLevel()) : null;
        Boolean forMe = viewer.hasSkillLevel()
                ? Boolean.valueOf(slot.covers(viewer.skillLevel())
                        && slot.seatsLeft() > 0
                        && meetup.status().isOpen()
                        && !meetup.isHostedBy(viewer.memberId())
                        && meetup.genderCondition().matches(viewer.gender()))
                : null;
        return new MeetupSlotResponse(
                slot.id(),
                slot.minSkillLevel(),
                slot.maxSkillLevel(),
                slot.label(),
                slot.capacity(),
                slot.takenCount(),
                slot.seatsLeft(),
                forMe,
                myLevelInRange);
    }
}
