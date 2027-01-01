package com.minton.match.meetup.domain;

/**
 * 참가의 상태 (S08, S10).
 *
 * <p>주최자가 참가자를 내보내는 것(S11의 나머지)은 알림과 함께 하므로 그때 값을 더한다.
 */
public enum ParticipationStatus {

    /** 참가 중이다. 이 상태만 구간 정원을 차지한다. */
    JOINED,

    /** 본인이 취소했다 (S10). */
    CANCELED,

    /** 주최자가 글을 취소했다 (D41). */
    CANCELED_BY_HOST;

    public boolean isJoined() {
        return this == JOINED;
    }
}
