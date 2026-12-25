package com.minton.match.auth.web.dto;

import com.minton.match.auth.service.Tokens;

public record TokensResponse(
        String accessToken, long accessTokenExpiresIn, String refreshToken, long refreshTokenExpiresIn) {

    public static TokensResponse from(Tokens tokens) {
        return new TokensResponse(
                tokens.accessToken(),
                tokens.accessTokenExpiresIn(),
                tokens.refreshToken(),
                tokens.refreshTokenExpiresIn());
    }
}
