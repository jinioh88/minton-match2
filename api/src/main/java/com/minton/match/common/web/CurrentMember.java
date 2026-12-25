package com.minton.match.common.web;

import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.common.error.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 토큰에서 회원 번호를 꺼낸다. */
public final class CurrentMember {

    private CurrentMember() {}

    public static Long id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new BusinessException(AuthErrorCode.UNAUTHORIZED, "인증 정보 없음");
        }
        return Long.valueOf(authentication.getName());
    }
}
