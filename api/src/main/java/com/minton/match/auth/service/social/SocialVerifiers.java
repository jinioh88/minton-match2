package com.minton.match.auth.service.social;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.common.error.BusinessException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 제공사별 확인기를 모아 둔다. 아직 붙이지 않은 제공사로 요청하면 막는다. */
@Component
public class SocialVerifiers {

    private final Map<SocialProvider, SocialVerifier> verifiers = new EnumMap<>(SocialProvider.class);

    public SocialVerifiers(List<SocialVerifier> verifiers) {
        verifiers.forEach(verifier -> this.verifiers.put(verifier.provider(), verifier));
    }

    public SocialUser verify(SocialProvider provider, String providerAccessToken) {
        SocialVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new BusinessException(AuthErrorCode.PROVIDER_NOT_SUPPORTED, provider.name());
        }
        return verifier.verify(providerAccessToken);
    }
}
