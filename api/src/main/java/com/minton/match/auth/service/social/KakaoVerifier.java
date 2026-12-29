package com.minton.match.auth.service.social;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.common.error.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 카카오 토큰 확인.
 *
 * <p><a href="https://developers.kakao.com/docs/latest/ko/kakaologin/rest-api">토큰 정보 보기</a>를 불러 회원 번호와 앱 번호를
 * 받고, 우리 앱에 발급된 토큰인지 확인한다. 이메일이나 닉네임은 받지 않는다.
 */
@Component
public class KakaoVerifier implements SocialVerifier {

    private static final Logger log = LoggerFactory.getLogger(KakaoVerifier.class);

    /** HTTP 헤더에 담을 수 있는 문자만 허용한다. 아니면 카카오를 부르지 않고 바로 막는다. */
    private static final java.util.regex.Pattern HEADER_SAFE =
            java.util.regex.Pattern.compile("^[\\x21-\\x7E]+$");

    private final RestClient restClient;
    private final Long appId;

    public KakaoVerifier(RestClient.Builder restClientBuilder, KakaoProperties properties) {
        this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
        this.appId = properties.appId();
        if (appId == null) {
            log.warn("카카오 앱 번호(social.kakao.app-id)가 설정되지 않아 카카오 로그인이 동작하지 않는다");
        }
    }

    @Override
    public SocialProvider provider() {
        return SocialProvider.KAKAO;
    }

    @Override
    public SocialUser verify(String providerAccessToken) {
        if (appId == null) {
            throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN, "카카오 앱 번호가 설정되지 않음");
        }
        if (providerAccessToken == null || !HEADER_SAFE.matcher(providerAccessToken).matches()) {
            // 토큰 값은 로그에 남기지 않는다.
            throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN, "토큰 형식이 올바르지 않음");
        }

        TokenInfo info;
        try {
            info = restClient
                    .get()
                    .uri("/v1/user/access_token_info")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + providerAccessToken)
                    .retrieve()
                    .body(TokenInfo.class);
        } catch (RestClientException | IllegalArgumentException e) {
            // 토큰이 틀렸거나 만료됐을 때도 여기로 온다. 토큰 값은 로그에 남기지 않는다.
            throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN, "카카오 토큰 확인 실패: " + e.getMessage());
        }

        if (info == null || info.id() == null || info.appId() == null) {
            throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN, "카카오 응답에 회원 번호나 앱 번호가 없음");
        }
        if (!appId.equals(info.appId())) {
            throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN, "다른 앱에 발급된 카카오 토큰");
        }
        return new SocialUser(SocialProvider.KAKAO, String.valueOf(info.id()));
    }

    /**
     * 카카오 토큰 정보 응답.
     *
     * @param id 카카오 회원 번호
     * @param appId 토큰이 발급된 앱 번호
     */
    record TokenInfo(Long id, @com.fasterxml.jackson.annotation.JsonProperty("app_id") Long appId) {}
}
