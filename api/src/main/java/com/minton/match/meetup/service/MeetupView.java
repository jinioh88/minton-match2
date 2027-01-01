package com.minton.match.meetup.service;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.MeetupStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 모집 글에 <b>지금 몇 명이 찼는지</b>를 함께 들고 있는 읽기 모델.
 *
 * <p>자리 계산을 엔티티에 두지 않는 이유는, 승인된 참가자 수가 글이 아니라 참가 기록에 있기 때문이다. 카드 스무 장을 보여줄 때 글마다 세면 조회가
 * 스무 번 더 나가므로, {@link MeetupViewFactory}가 한 번에 세어 이 모델에 담는다.
 *
 * @param takenBySlot 구간 번호 → 참가 중인 인원 수
 * @param participantComposition 참가자의 급수별 인원 수. <b>참가할 때의 급수</b>로 센다 (D51)
 */
public record MeetupView(
        Meetup meetup, Map<Long, Integer> takenBySlot, Map<SkillLevel, Integer> participantComposition) {

    /** 참가자가 아직 없는 글. 글을 막 올렸을 때 쓴다. */
    public static MeetupView empty(Meetup meetup) {
        return new MeetupView(meetup, Map.of(), Map.of());
    }

    public Long id() {
        return meetup.id();
    }

    public int takenCount(MeetupSlot slot) {
        return takenBySlot.getOrDefault(slot.id(), 0);
    }

    public int seatsLeft(MeetupSlot slot) {
        return slot.capacity() - takenCount(slot);
    }

    /** 이 급수가 들어갈 수 있는 구간. */
    public Optional<MeetupSlot> slotFor(SkillLevel level) {
        return meetup.slotFor(level);
    }

    /** 초심을 받는 구간이 있는지. 자리가 찼어도 참이다 (B7, D22). */
    public boolean beginnerWelcome() {
        return meetup.isBeginnerWelcome();
    }

    /** 초심이 들어갈 수 있는 구간의 남은 자리 합계. 배지를 보일지는 이 값으로 정한다 (D22). */
    public int beginnerSeatsLeft() {
        return meetup.slots().stream()
                .filter(slot -> slot.covers(SkillLevel.BEGINNER))
                .mapToInt(this::seatsLeft)
                .sum();
    }

    /**
     * 이 사람이 신청할 자리가 있는지 (D23).
     *
     * <p>네 가지를 모두 본다: 급수가 드는 구간이 있고, 자리가 남았고, 성별 조건이 맞고, 내가 올린 글이 아니다.
     */
    public boolean isForMember(Long memberId, SkillLevel skillLevel, Gender gender) {
        if (memberId == null || skillLevel == null || meetup.isHostedBy(memberId) || !meetup.status().isOpen()) {
            return false;
        }
        if (!meetup.genderCondition().matches(gender)) {
            return false;
        }
        return slotFor(skillLevel).map(slot -> seatsLeft(slot) > 0).orElse(false);
    }

    /** 이 구간에 이 사람의 자리가 있는지. 구간 줄의 `내 급수` 표시에 쓴다. */
    public boolean isForMember(MeetupSlot slot, Long memberId, SkillLevel skillLevel, Gender gender) {
        return slot.covers(skillLevel)
                && seatsLeft(slot) > 0
                && meetup.status().isOpen()
                && !meetup.isHostedBy(memberId)
                && meetup.genderCondition().matches(gender);
    }

    /**
     * 급수별 인원수 (B9).
     *
     * <p>주최자(D29), 확보한 인원, <b>승인된 참가자</b>를 합친다. 인원이 0인 급수는 넣지 않고 높은 급수부터 돌려준다.
     *
     * <p>취소된 글은 보여줄 구성이 없으므로 빈 목록이다 (D31).
     */
    public Map<SkillLevel, Integer> composition() {
        if (meetup.status() == MeetupStatus.CANCELED) {
            return Map.of();
        }
        Map<SkillLevel, Integer> counts = new LinkedHashMap<>(meetup.compositionWithoutParticipants());
        participantComposition.forEach((level, count) -> counts.merge(level, count, Integer::sum));

        Map<SkillLevel, Integer> ordered = new LinkedHashMap<>();
        List<SkillLevel> highestFirst = new ArrayList<>(List.of(SkillLevel.values()));
        Collections.reverse(highestFirst);
        for (SkillLevel level : highestFirst) {
            Integer count = counts.get(level);
            if (count != null && count > 0) {
                ordered.put(level, count);
            }
        }
        return ordered;
    }
}
