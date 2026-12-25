package com.minton.match.auth.service.social;

import com.minton.match.auth.domain.SocialProvider;

/** 앱이 보낸 제공사 토큰이 우리 앱에 발급된 것인지 확인한다. */
public interface SocialVerifier {

    SocialProvider provider();

    /**
     * @throws com.minton.match.common.error.BusinessException 토큰을 확인하지 못했을 때
     */
    SocialUser verify(String providerAccessToken);
}
