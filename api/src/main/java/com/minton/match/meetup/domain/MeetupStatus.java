package com.minton.match.meetup.domain;

/**
 * 모집 글의 상태.
 *
 * <p>관리자가 숨긴 글(S20)은 그때 값을 더한다.
 */
public enum MeetupStatus {

    /** 모집 중. */
    OPEN,

    /** 마감. 시작 시각이 지나면 자동으로 이렇게 된다(B6, D32). 주최자가 직접 마감하는 것은 S11이다. */
    CLOSED,

    /** 주최자가 취소했다(S11). */
    CANCELED;

    public boolean isOpen() {
        return this == OPEN;
    }
}
