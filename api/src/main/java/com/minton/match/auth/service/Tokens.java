package com.minton.match.auth.service;

/** 발급한 토큰 묶음. */
public record Tokens(
        String accessToken, long accessTokenExpiresIn, String refreshToken, long refreshTokenExpiresIn) {}
