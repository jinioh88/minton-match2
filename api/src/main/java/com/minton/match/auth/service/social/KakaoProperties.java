package com.minton.match.auth.service.social;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 카카오 로그인 설정.
 *
 * @param appId 카카오 개발자 앱의 번호. 받은 토큰이 이 앱에 발급된 것인지 확인하는 데 쓴다. 등록 전에는 비어 있다
 * @param baseUrl 카카오 API 주소. 테스트에서 바꾼다
 */
@ConfigurationProperties(prefix = "social.kakao")
public record KakaoProperties(Long appId, String baseUrl) {

    public KakaoProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://kapi.kakao.com";
        }
    }
}
