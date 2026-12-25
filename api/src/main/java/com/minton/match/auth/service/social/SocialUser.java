package com.minton.match.auth.service.social;

import com.minton.match.auth.domain.SocialProvider;

/**
 * 제공사가 확인해 준 사용자.
 *
 * @param provider 제공사
 * @param providerUserId 제공사의 회원 번호. 이것만으로 사용자를 구분한다(ADR 0003)
 */
public record SocialUser(SocialProvider provider, String providerUserId) {}
