package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.Participant;

/**
 * 이 글에 대한 <b>내 상태</b>. 모집 글 상세에 더해지는 값들이다.
 *
 * <p>신청과 참가 기록은 취소하고 다시 신청할 수 있어 여럿일 수 있는데(D38), 여기 담기는 것은 <b>가장 최근 것 하나</b>다.
 *
 * <p>화면이 지금 상태를 읽는 순서는 ① 신청이 있고 {@code APPROVED}가 아니면 그 신청 상태 ② 아니면 참가 상태 ③ 둘 다 없으면 신청 가능
 * 여부다 (app R7).
 *
 * @param application 가장 최근 신청. 없으면 {@code null}
 * @param participation 가장 최근 참가. 없으면 {@code null}
 * @param rejectedBefore 이 글에서 거절당한 적이 있는지. 그러면 다시 신청할 수 없다 (D39)
 * @param removedBefore 이 글에서 내보내진 적이 있는지. 거절과 같이 다시 신청할 수 없다 (N5)
 * @param pendingApplicationCount 승인을 기다리는 신청 수. <b>주최자에게만</b> 채운다 (A11)
 * @param conflict 같은 시간에 가기로 한 모임. 모집 중인 글을 보는 회원에게만 채운다
 */
public record MyMeetupState(
        Application application,
        Participant participation,
        boolean rejectedBefore,
        boolean removedBefore,
        Integer pendingApplicationCount,
        ScheduleConflict conflict) {

    private static final MyMeetupState ANONYMOUS = new MyMeetupState(null, null, false, false, null, null);

    /** 비회원과 프로필을 끝내지 않은 회원. 더해지는 값이 하나도 없다 (D27). */
    public static MyMeetupState anonymous() {
        return ANONYMOUS;
    }

    public boolean isParticipating() {
        return participation != null && participation.status().isJoined();
    }

    public boolean isPendingApplication() {
        return application != null && application.status().isPending();
    }
}
