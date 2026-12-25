package com.minton.match.auth.web.dto;

import com.minton.match.auth.domain.SocialProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * @param provider 제공사
 * @param providerAccessToken 앱이 제공사 SDK에서 받은 토큰
 */
public record SocialLoginRequest(
        @NotNull SocialProvider provider, @NotBlank String providerAccessToken) {}
