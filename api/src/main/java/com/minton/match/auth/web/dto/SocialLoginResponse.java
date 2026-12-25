package com.minton.match.auth.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.auth.service.AuthResult;

/**
 * 소셜 로그인 결과. {@code result}로 구분한다.
 *
 * <ul>
 *   <li>{@code LOGIN}: {@code member}와 {@code tokens}가 들어 있다
 *   <li>{@code SIGNUP_REQUIRED}: {@code signupToken}이 들어 있다
 * </ul>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SocialLoginResponse(
        Result result,
        LoginMemberResponse member,
        TokensResponse tokens,
        String signupToken,
        Long signupTokenExpiresIn) {

    public enum Result {
        LOGIN,
        SIGNUP_REQUIRED
    }

    public static SocialLoginResponse from(AuthResult result) {
        return switch (result) {
            case AuthResult.LoggedIn loggedIn -> new SocialLoginResponse(
                    Result.LOGIN,
                    LoginMemberResponse.from(loggedIn.member()),
                    TokensResponse.from(loggedIn.tokens()),
                    null,
                    null);
            case AuthResult.SignupRequired signupRequired -> new SocialLoginResponse(
                    Result.SIGNUP_REQUIRED, null, null, signupRequired.signupToken(), signupRequired.expiresIn());
        };
    }
}
