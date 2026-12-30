package com.minton.match.meetup.service;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.MeetupType;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * 모집 글 올리기 요청 (S03).
 *
 * @param slots 급수 구간. 서로 겹칠 수 없다
 * @param reservedMembers 이미 확보한 인원. 정원에는 넣지 않는다(B9)
 * @param feeWon {@code 0}은 무료, {@code null}은 적지 않은 것(D21)
 */
public record MeetupCreateCommand(
        MeetupType type,
        Instant startAt,
        Instant endAt,
        String areaCode,
        String placeName,
        List<SlotCommand> slots,
        List<ReservedCommand> reservedMembers,
        GenderCondition genderCondition,
        Set<MatchType> matchTypes,
        Integer feeWon,
        String description) {

    public record SlotCommand(SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {}

    public record ReservedCommand(SkillLevel skillLevel, int count) {}
}
