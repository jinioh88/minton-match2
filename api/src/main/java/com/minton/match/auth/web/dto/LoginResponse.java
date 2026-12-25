package com.minton.match.auth.web.dto;

import com.minton.match.auth.service.AuthResult;

/** 가입을 마쳤을 때의 응답. */
public record LoginResponse(
        SocialLoginResponse.Result result, LoginMemberResponse member, TokensResponse tokens) {

    public static LoginResponse from(AuthResult.LoggedIn loggedIn) {
        return new LoginResponse(
                SocialLoginResponse.Result.LOGIN,
                LoginMemberResponse.from(loggedIn.member()),
                TokensResponse.from(loggedIn.tokens()));
    }
}
