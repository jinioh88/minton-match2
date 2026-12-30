package com.minton.match.meetup.domain;

/** 모집 글의 유형 (B1, D26). */
public enum MeetupType {

    /** 모임 게스트. 동호회나 모임에서 자리를 채운다. */
    CLUB_GUEST("모임 게스트"),

    /** 개인. 개인이 사람을 모은다. */
    PERSONAL("개인");

    private final String label;

    MeetupType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
