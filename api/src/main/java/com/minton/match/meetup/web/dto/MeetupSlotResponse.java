package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.service.MeetupView;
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

    /**
     * 내 신청·참가와 신청자 정보에 끼워 넣는 구간.
     *
     * <p>정원과 인원은 <b>실제 값</b>을 넣는다. 화면이 이 값으로 자리가 남았는지 판단한다. 내 급수 표시
     * ({@code forMe}, {@code myLevelInRange})는 넣지 않는다 — 그 자리에서는 누구의 급수를 견줄지가 분명하지 않고,
     * 같은 응답의 {@code slots}에 들어 있다.
     */
    public static MeetupSlotResponse ofCounts(MeetupView view, MeetupSlot slot) {
        return new MeetupSlotResponse(
                slot.id(),
                slot.minSkillLevel(),
                slot.maxSkillLevel(),
                slot.label(),
                slot.capacity(),
                view.takenCount(slot),
                view.seatsLeft(slot),
                null,
                null);
    }

    public static MeetupSlotResponse of(MeetupView view, MeetupSlot slot, MeetupViewer viewer) {
        Boolean myLevelInRange = viewer.hasSkillLevel() ? slot.covers(viewer.skillLevel()) : null;
        Boolean forMe = viewer.hasSkillLevel()
                ? Boolean.valueOf(
                        view.isForMember(slot, viewer.memberId(), viewer.skillLevel(), viewer.gender()))
                : null;
        return new MeetupSlotResponse(
                slot.id(),
                slot.minSkillLevel(),
                slot.maxSkillLevel(),
                slot.label(),
                slot.capacity(),
                view.takenCount(slot),
                view.seatsLeft(slot),
                forMe,
                myLevelInRange);
    }
}
