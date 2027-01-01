package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.service.MeetupView;
import java.time.Instant;

/**
 * 내 신청 (S07).
 *
 * <p>기록이 여럿일 수 있어(취소하고 다시 신청, D38) <b>가장 최근 것 하나</b>만 담는다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MyApplicationResponse(
        Long applicationId,
        ApplicationStatus status,
        MeetupSlotResponse slot,
        String message,
        Instant appliedAt,
        Instant decidedAt) {

    /** 신청한 적이 없으면 {@code null}. 응답에서 항목 자체가 빠진다. */
    public static MyApplicationResponse of(Application application, MeetupView view) {
        if (application == null) {
            return null;
        }
        return new MyApplicationResponse(
                application.id(),
                application.status(),
                MeetupSlotResponse.ofCounts(view, application.slot()),
                application.message(),
                application.appliedAt(),
                application.decidedAt());
    }
}
