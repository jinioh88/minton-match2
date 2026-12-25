package com.minton.match.common.config;

import com.minton.match.member.domain.MemberStatus;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * 접근 토큰을 권한으로 바꾼다.
 *
 * <p>회원 상태에 따라 권한이 다르다. 프로필을 입력하지 않은 회원은 {@code ROLE_SIGNUP}만 받아 조회와 프로필 입력만 할 수 있다(T15).
 *
 * <p>가입 토큰을 접근 토큰처럼 쓰는 것도 여기서 막는다.
 */
@Component
public class MemberJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    public static final String ROLE_MEMBER = "ROLE_MEMBER";
    public static final String ROLE_SIGNUP = "ROLE_SIGNUP";

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        if (!"ACCESS".equals(jwt.getClaimAsString("purpose"))) {
            throw new InvalidBearerTokenException("접근 토큰이 아닙니다");
        }
        String status = jwt.getClaimAsString("status");
        if (status == null) {
            throw new InvalidBearerTokenException("회원 상태가 없습니다");
        }
        List<GrantedAuthority> authorities =
                switch (MemberStatus.valueOf(status)) {
                    case ACTIVE -> List.of(new SimpleGrantedAuthority(ROLE_MEMBER));
                    case PROFILE_REQUIRED -> List.of(new SimpleGrantedAuthority(ROLE_SIGNUP));
                };
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }
}
