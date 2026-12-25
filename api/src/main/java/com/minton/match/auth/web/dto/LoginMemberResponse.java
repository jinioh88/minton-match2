package com.minton.match.auth.web.dto;

import com.minton.match.member.domain.Member;
import com.minton.match.member.domain.MemberStatus;

/**
 * @param nickname 프로필을 입력하기 전에는 {@code null}
 */
public record LoginMemberResponse(Long memberId, MemberStatus status, String nickname) {

    public static LoginMemberResponse from(Member member) {
        return new LoginMemberResponse(member.id(), member.status(), member.nickname());
    }
}
