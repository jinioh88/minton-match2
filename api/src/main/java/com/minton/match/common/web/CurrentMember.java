package com.minton.match.common.web;

import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.common.config.MemberJwtAuthenticationConverter;
import com.minton.match.common.error.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import java.time.Instant;

/** 토큰에서 회원 번호를 꺼낸다. */
public final class CurrentMember {

    private CurrentMember() {}

    /**
     * 토큰이 있으면 회원 번호, 없으면 {@code null}.
     *
     * <p>비회원도 볼 수 있는 조회에서 쓴다. <b>토큰이 틀렸을 때는 여기까지 오지 않는다.</b> Spring Security가 먼저 검증해 401을
     * 내보내므로, 만료된 토큰을 가진 사람이 조용히 비회원으로 처리되지 않는다.
     */
    public static Long idOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            return null;
        }
        return isMember(authentication) ? Long.valueOf(authentication.getName()) : null;
    }

    /**
     * 프로필을 끝내지 않은 회원이 토큰을 들고 온 것인지.
     *
     * <p>조회에서는 비회원과 같게 다루지만(D27), 신청할 수 없는 이유는 "가입이 필요해요"가 아니라 "프로필을 끝내 주세요"여야 한다.
     */
    public static boolean isProfileRequired() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> MemberJwtAuthenticationConverter.ROLE_SIGNUP.equals(authority.getAuthority()));
    }

    /**
     * 가입을 마친 회원({@code ACTIVE})인지.
     *
     * <p>프로필을 끝내지 않은 회원({@code PROFILE_REQUIRED})은 비회원과 같게 본다. 급수가 없어 자리를 가릴 수 없고, 주최자 닉네임도
     * 보여주지 않는다(D27).
     */
    private static boolean isMember(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> MemberJwtAuthenticationConverter.ROLE_MEMBER.equals(authority.getAuthority()));
    }

    /**
     * 지금 쓰는 접근 토큰이 발급된 시각. 토큰이 없으면 {@code null}.
     *
     * <p><b>푸시 기기 등록에서만 쓴다.</b> 로그아웃 뒤에 남은 토큰으로 기기가 다시 등록되는 것을 막는다
     * (app R11 ③, R13 ①). 다른 주소는 토큰이 만료될 때까지 그대로 쓴다.
     */
    public static Instant issuedAt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getIssuedAt();
        }
        return null;
    }

    public static Long id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new BusinessException(AuthErrorCode.UNAUTHORIZED, "인증 정보 없음");
        }
        return Long.valueOf(authentication.getName());
    }
}
