package com.minton.match.support;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.auth.service.social.SocialUser;
import com.minton.match.auth.service.social.SocialVerifier;
import com.minton.match.common.error.BusinessException;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 카카오 서버를 부르지 않고 토큰을 확인한 척한다.
 *
 * <p>`valid-`로 시작하는 토큰은 그 뒤를 회원 번호로 보고, 나머지는 막는다. 실제 카카오 응답을 읽는 부분은 {@code KakaoVerifierTest}에서 따로
 * 확인한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class StubSocialVerifier {

    public static final String VALID_PREFIX = "valid-";

    public static String tokenFor(String providerUserId) {
        return VALID_PREFIX + providerUserId;
    }

    @Bean
    @Primary
    SocialVerifier stubKakaoVerifier() {
        return new SocialVerifier() {

            @Override
            public SocialProvider provider() {
                return SocialProvider.KAKAO;
            }

            @Override
            public SocialUser verify(String providerAccessToken) {
                if (providerAccessToken == null || !providerAccessToken.startsWith(VALID_PREFIX)) {
                    throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN, "대역이 막음");
                }
                return new SocialUser(
                        SocialProvider.KAKAO, providerAccessToken.substring(VALID_PREFIX.length()));
            }
        };
    }
}
