package com.minton.match.member.domain;

/** 회원 상태. */
public enum MemberStatus {
    /** 약관까지 동의했고 프로필을 입력해야 한다. 조회 말고는 할 수 없다. */
    PROFILE_REQUIRED,
    /** 모든 기능을 쓸 수 있다. */
    ACTIVE
}
