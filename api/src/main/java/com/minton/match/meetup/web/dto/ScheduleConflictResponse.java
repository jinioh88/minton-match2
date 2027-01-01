package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.service.ScheduleConflict;

/**
 * 같은 시간에 이미 가기로 한 모임이 있는지 (D40, D56).
 *
 * <p>서버는 막지 않고 알려만 준다. 화면이 안내한다.
 *
 * <ul>
 *   <li>{@code APPLIED} → `같은 시간에 신청한 모임이 있어요`
 *   <li>{@code GOING} → `같은 시간에 가기로 한 모임이 있어요`
 * </ul>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScheduleConflictResponse(ScheduleConflict.Kind kind, Long meetupId) {

    /** 모집 중이 아닌 글과 비회원에게는 {@code null}. */
    public static ScheduleConflictResponse of(ScheduleConflict conflict) {
        if (conflict == null) {
            return null;
        }
        return new ScheduleConflictResponse(conflict.kind(), conflict.meetupId());
    }
}
