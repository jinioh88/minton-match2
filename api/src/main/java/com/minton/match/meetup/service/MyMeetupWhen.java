package com.minton.match.meetup.service;

/**
 * 예정과 지난 모임을 가르는 기준 (D52).
 *
 * <p><b>종료 시각으로 가른다.</b> 시작 시각이 아니다 — 치고 있는 중에도 `내 모임`에서 찾을 수 있어야 한다.
 */
public enum MyMeetupWhen {

    /** 종료 시각이 지나지 않은 모임. 진행 중인 모임도 여기 들어간다. */
    UPCOMING,

    /** 종료 시각이 지난 모임. */
    PAST
}
