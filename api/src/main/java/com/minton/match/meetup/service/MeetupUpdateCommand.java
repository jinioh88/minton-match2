package com.minton.match.meetup.service;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.MeetupType;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * 모집 글 수정 (S11의 나머지, N1·N2).
 *
 * <p><b>보낸 항목만 바꾼다.</b> 보내지 않은 항목은 {@code null}이고 그대로 둔다. {@code feeWon}과 {@code description}은
 * {@code null}을 보내 지울 수 있어서 {@link Optional} 상자에 담는다 — 상자가 {@code null}이면 보내지 않은 것, 상자 안이
 * {@code null}이면 지우라는 뜻이다. 프로필 수정과 같은 방식이다.
 *
 * @param version 상세에서 받은 판. 필수다. 다른 기기에서 먼저 고친 글을 덮어쓰지 않게 한다 (web R9 ⑥)
 * @param slots 보내면 구간 전체를 이 목록으로 맞춘다 (D57). 보내지 않으면 그대로 둔다
 * @param reservedMembers 보내면 전체를 맞춘다. 빈 목록이면 모두 지운다
 */
public record MeetupUpdateCommand(
        int version,
        MeetupType type,
        Instant startAt,
        Instant endAt,
        String areaCode,
        String placeName,
        List<SlotCommand> slots,
        List<ReservedCommand> reservedMembers,
        GenderCondition genderCondition,
        Set<MatchType> matchTypes,
        Optional<Integer> feeWon,
        Optional<String> description) {

    /**
     * 급수 구간 하나.
     *
     * @param slotId 고칠 구간의 번호. <b>{@code null}이면 새 구간이다</b> (app R10 ③)
     */
    public record SlotCommand(Long slotId, SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {}

    public record ReservedCommand(SkillLevel skillLevel, int count) {}

    /** 지울 수 있는 항목을 담는 상자. "보내지 않음"과 "{@code null}로 지움"을 가른다. */
    public record Optional<T>(T value) {

        public static <T> Optional<T> of(T value) {
            return new Optional<>(value);
        }
    }

    /** 일시·동네·장소 가운데 하나라도 바꾸려 하는지. 이 셋만 신청자와 참가자에게 알린다 (B4). */
    public boolean touchesScheduleOrPlace() {
        return startAt != null || endAt != null || areaCode != null || placeName != null;
    }

    /**
     * 빈자리가 생길 수 있는 항목을 건드리는지 (N11).
     *
     * <p>구간·성별 조건·동네·일시다. "넓어졌는지"를 따지지 않고 넓게 잡는 이유는, 중복 방지(N13)가 어차피 받은 적 있는 사람을 거르고
     * 좁아진 변경이면 받을 사람이 아무도 남지 않기 때문이다.
     */
    public boolean touchesSeatConditions() {
        return slots != null || genderCondition != null || areaCode != null || startAt != null || endAt != null;
    }

    /** {@code version} 말고 바꿀 항목을 하나도 보내지 않았는지. */
    public boolean isEmpty() {
        return type == null
                && startAt == null
                && endAt == null
                && areaCode == null
                && placeName == null
                && slots == null
                && reservedMembers == null
                && genderCondition == null
                && matchTypes == null
                && feeWon == null
                && description == null;
    }
}
