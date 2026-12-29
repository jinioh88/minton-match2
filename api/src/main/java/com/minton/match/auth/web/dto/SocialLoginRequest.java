package com.minton.match.auth.web.dto;

import com.minton.match.auth.domain.SocialProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * @param provider 제공사
 * @param providerAccessToken 앱이 제공사 SDK에서 받은 토큰
 */
public record SocialLoginRequest(
        @NotNull(message = "로그인 방법을 골라 주세요") SocialProvider provider,
        @NotBlank(message = "로그인 정보가 없어요. 다시 시도해 주세요") String providerAccessToken) {}
