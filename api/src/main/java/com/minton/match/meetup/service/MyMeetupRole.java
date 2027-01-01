package com.minton.match.meetup.service;

/** 내 모임에서 내가 맡은 역할 (S12). */
public enum MyMeetupRole {

    /** 내가 올린 모임. 주최자는 자기 모임에서 이것만 가진다 (D55). */
    HOST,

    /** 내가 신청한 모임. 기다리는 중, 거절, 취소를 모두 담는다. */
    APPLICANT,

    /** 내가 참가한 모임. 취소한 참가도 담는다. */
    PARTICIPANT
}
