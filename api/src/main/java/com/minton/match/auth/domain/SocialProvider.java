package com.minton.match.auth.domain;

/**
 * 로그인 제공사(A1, Q1).
 *
 * <p>지금은 카카오만 동작한다. 나머지는 확인하는 쪽(SocialVerifier)을 붙이면서 열린다.
 */
public enum SocialProvider {
    KAKAO,
    NAVER,
    GOOGLE,
    APPLE,
    FACEBOOK
}
