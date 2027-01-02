package com.minton.match.notification.domain;

/**
 * 알림을 누르면 열 화면 (app R11 ⑤).
 *
 * <p><b>종류가 아니라 알림마다 정한다.</b> 같은 종류라도 받는 사람에 따라 다르기 때문이다 — 모임 전 안내는
 * 주최자에게는 모임 관리, 참가자에게는 상세다.
 *
 * <p>앱이 모르는 값이 오면 `내 모임`을 연다(app의 화면 제안). 값을 더해도 앱이 멈추지 않는다.
 */
public enum NotificationScreen {

    /** 모집 글 상세 (A02) */
    MEETUP_DETAIL,

    /** 모임 관리 (A11) */
    MEETUP_MANAGE
}
