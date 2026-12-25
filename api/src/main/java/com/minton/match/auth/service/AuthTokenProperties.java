package com.minton.match.auth.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 토큰 수명과 서명 열쇠 (D11).
 *
 * @param secret 접근 토큰 서명 열쇠. 32바이트 이상이어야 한다. 운영에서는 환경 변수로 받는다
 * @param accessTokenTtl 접근 토큰 수명
 * @param refreshTokenTtl 갱신 토큰 수명
 * @param signupTokenTtl 가입 토큰 수명
 */
@ConfigurationProperties(prefix = "auth.token")
public record AuthTokenProperties(
        String secret, Duration accessTokenTtl, Duration refreshTokenTtl, Duration signupTokenTtl) {

    public AuthTokenProperties {
        if (accessTokenTtl == null) {
            accessTokenTtl = Duration.ofMinutes(30);
        }
        if (refreshTokenTtl == null) {
            refreshTokenTtl = Duration.ofDays(30);
        }
        if (signupTokenTtl == null) {
            signupTokenTtl = Duration.ofMinutes(10);
        }
    }
}
