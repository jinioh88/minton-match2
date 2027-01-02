package com.minton.match.notification.domain;

/**
 * 알림의 종류 (G1, S13, S14).
 *
 * <p>새 채팅 메시지(S15)와 노쇼 표시(S22)는 해당 스토리에서 더한다.
 *
 * <p><b>여는 화면은 여기에 두지 않는다.</b> 받는 사람에 따라 다르기 때문이다 — 모임 전 안내는 주최자에게는
 * 모임 관리, 참가자에게는 상세다(app의 화면 제안). 그래서 화면은 알림마다 저장한다({@link NotificationScreen}).
 */
public enum NotificationType {

    /** 주최자에게: 새 신청이 왔다 (S07) */
    APPLICATION_RECEIVED,

    /** 신청자에게: 승인됐다 (S08) */
    APPLICATION_APPROVED,

    /** 신청자에게: 거절됐다 (S08) */
    APPLICATION_REJECTED,

    /** 주최자에게: 참가자가 취소했다 (S10). 승인 전의 신청 취소는 보내지 않는다 (N12) */
    PARTICIPANT_CANCELED,

    /** 내보내진 사람에게 (C11, N4) */
    PARTICIPANT_REMOVED,

    /** 기다리는 신청자와 참가자에게: 일시나 장소가 바뀌었다 (B4). 참가비는 알리지 않는다 */
    MEETUP_UPDATED,

    /** 기다리는 신청자와 참가자에게: 주최자가 글을 취소했다 (S11) */
    MEETUP_CANCELED,

    /** 주최자와 참가자에게: 내일 모임이 있다 (N6) */
    MEETUP_REMINDER,

    /** 조건이 맞는 회원에게: 갈 수 있는 자리가 났다 (S14, B8) */
    SEAT_AVAILABLE;

    /**
     * Android의 알림 채널. 채널은 앱이 만들고 서버는 이름만 보낸다 (app R11 ⑥, D39).
     *
     * <p>둘로 나눈 이유는 <b>빈자리 알림만 기기 설정에서 따로 끄고 싶을 수 있어서</b>다. 종류별로 끄기(S16)를
     * 만들기 전까지는 이것이 유일한 방법이다.
     */
    public String channelId() {
        return this == SEAT_AVAILABLE ? "seat_alert" : "meetup_news";
    }

    /** 빈자리 알림인지. 조용한 시간(N7)과 하루 5건(N8), 하루 한 번(N13)이 이것에만 적용된다. */
    public boolean isSeatAlert() {
        return this == SEAT_AVAILABLE;
    }
}
