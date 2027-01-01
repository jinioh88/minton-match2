package com.minton.match.meetup.domain;

/**
 * 신청의 상태 (S07, S08).
 *
 * <p>승인된 신청은 참가 기록을 만든다. <b>참가를 취소해도 신청은 {@link #APPROVED}로 남는다</b> — 주최자가 승인했던 사실은 그대로이고, 취소된
 * 것은 그 결과인 참가다.
 */
public enum ApplicationStatus {

    /** 주최자의 승인을 기다린다. */
    PENDING,

    /** 승인됐다. 참가자가 됐다. */
    APPROVED,

    /** 거절됐다. 그 글에는 다시 신청할 수 없다 (D39). */
    REJECTED,

    /** 본인이 승인 전에 취소했다. 다시 신청할 수 있다 (D38). */
    CANCELED,

    /** 주최자가 처리하지 않은 채 시작 시각이 지났다 (D37). */
    EXPIRED,

    /** 주최자가 글을 취소했다 (D41). */
    CANCELED_BY_HOST;

    public boolean isPending() {
        return this == PENDING;
    }

    /** 이 신청이 아직 살아 있는지. 한 글에 유효한 신청은 회원당 하나다. */
    public boolean isEffective() {
        return this == PENDING || this == APPROVED;
    }
}
