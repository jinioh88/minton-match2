package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.domain.MeetupChangedField;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.service.MeetupView;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * 내 신청 (S07).
 *
 * <p>기록이 여럿일 수 있어(취소하고 다시 신청, D38) <b>가장 최근 것 하나</b>만 담는다.
 *
 * @param appliedSnapshot 신청할 때의 일시·동네·장소·참가비 (app R10 ①)
 * @param changedSinceApplied 신청할 때와 지금 값이 다른 항목. 같으면 빈 배열이다
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MyApplicationResponse(
        Long applicationId,
        ApplicationStatus status,
        MeetupSlotResponse slot,
        String message,
        Instant appliedAt,
        Instant decidedAt,
        AppliedSnapshotResponse appliedSnapshot,
        List<MeetupChangedField> changedSinceApplied) {

    /** 신청한 적이 없으면 {@code null}. 응답에서 항목 자체가 빠진다. */
    public static MyApplicationResponse of(Application application, Participant participation, MeetupView view) {
        if (application == null) {
            return null;
        }
        return new MyApplicationResponse(
                application.id(),
                application.status(),
                MeetupSlotResponse.ofCounts(view, application.slot()),
                application.message(),
                application.appliedAt(),
                application.decidedAt(),
                AppliedSnapshotResponse.of(application.appliedSnapshot()),
                changedSinceApplied(application, participation, view));
    }

    /** 신청자 보기처럼 내 참가를 함께 읽지 않는 곳에서 쓴다. 바뀐 항목은 비어 있다. */
    public static MyApplicationResponse of(Application application, MeetupView view) {
        return of(application, null, view);
    }

    /**
     * 신청할 때와 달라진 항목.
     *
     * <p><b>기다리는 중이거나 참가 중일 때만 채운다.</b> 그 밖에는 빈 배열이다 — 이미 떠난 사람에게
     * `신청한 뒤 바뀌었어요`를 보여줄 이유가 없다.
     *
     * <p>참가를 취소하거나 내보내져도 <b>신청은 {@code APPROVED}로 남으므로</b>(D62), 신청 상태만 보면
     * 떠난 사람에게도 채워진다. 그래서 참가 상태까지 함께 본다 (web이 짚은 것).
     */
    private static List<MeetupChangedField> changedSinceApplied(
            Application application, Participant participation, MeetupView view) {
        if (application.appliedSnapshot() == null) {
            return List.of();
        }
        boolean active = application.status() == ApplicationStatus.PENDING
                || (application.status() == ApplicationStatus.APPROVED
                        && participation != null
                        && participation.status().isJoined());
        if (!active) {
            return List.of();
        }
        Set<MeetupChangedField> changed = application.appliedSnapshot().changesAgainst(view.meetup());
        return List.copyOf(changed);
    }
}
