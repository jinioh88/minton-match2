package com.minton.match.notification.domain;

/** 알림의 발송 상태 (S13). */
public enum NotificationStatus {

    /** 보낼 것. 발송기가 집어 간다 */
    PENDING,

    /** 보내는 중. 5분이 지나도 이 상태면 회수한다 */
    SENDING,

    /** 보냈다 */
    SENT,

    /** 세 번까지 해 봤지만 못 보냈다. 더 보내지 않는다 */
    FAILED,

    /** 받을 기기가 없다. 알림이 안 왔다는 신고를 가릴 때 쓴다 */
    NO_DEVICE,

    /**
     * 보내지 않기로 했다 — 하루 5건을 넘었거나(N8) 아침에 자리가 차 있었다(N7).
     *
     * <p>이 상태가 되면 <b>중복 방지 값을 비운다.</b> 보내지 않은 알림이 다음 알림을 막으면 안 되기 때문이다.
     */
    SKIPPED;

    public boolean isPending() {
        return this == PENDING;
    }
}
