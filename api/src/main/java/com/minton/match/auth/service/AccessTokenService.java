package com.minton.match.auth.service;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.common.error.BusinessException;
import com.minton.match.member.domain.MemberStatus;
import java.time.Instant;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

/**
 * 접근 토큰과 가입 토큰을 만들고 읽는다.
 *
 * <p>둘 다 서명한 JWT이고 `purpose`로 구분한다. 가입 토큰은 아직 회원이 아닌 사람이 쓰므로 회원 번호 대신 제공사와 제공사 회원 번호를 담는다.
 */
@Service
public class AccessTokenService {

    static final String CLAIM_PURPOSE = "purpose";
    static final String CLAIM_STATUS = "status";
    static final String CLAIM_PROVIDER = "provider";
    static final String PURPOSE_ACCESS = "ACCESS";
    static final String PURPOSE_SIGNUP = "SIGNUP";

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final AuthTokenProperties properties;

    public AccessTokenService(JwtEncoder jwtEncoder, JwtDecoder jwtDecoder, AuthTokenProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.properties = properties;
    }

    public String createAccessToken(Long memberId, MemberStatus status, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(memberId))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(CLAIM_PURPOSE, PURPOSE_ACCESS)
                .claim(CLAIM_STATUS, status.name())
                .build();
        return encode(claims);
    }

    public String createSignupToken(SocialProvider provider, String providerUserId, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(providerUserId)
                .issuedAt(now)
                .expiresAt(now.plus(properties.signupTokenTtl()))
                .claim(CLAIM_PURPOSE, PURPOSE_SIGNUP)
                .claim(CLAIM_PROVIDER, provider.name())
                .build();
        return encode(claims);
    }

    /**
     * 가입 토큰을 읽는다.
     *
     * @throws BusinessException 만료됐거나 가입 토큰이 아닐 때
     */
    public SignupTokenPayload readSignupToken(String token) {
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(token);
        } catch (JwtException e) {
            throw new BusinessException(AuthErrorCode.SIGNUP_TOKEN_INVALID, e.getMessage());
        }
        if (!PURPOSE_SIGNUP.equals(jwt.getClaimAsString(CLAIM_PURPOSE))) {
            throw new BusinessException(AuthErrorCode.SIGNUP_TOKEN_INVALID, "가입 토큰이 아님");
        }
        String provider = jwt.getClaimAsString(CLAIM_PROVIDER);
        if (provider == null) {
            throw new BusinessException(AuthErrorCode.SIGNUP_TOKEN_INVALID, "제공사가 없음");
        }
        return new SignupTokenPayload(SocialProvider.valueOf(provider), jwt.getSubject());
    }

    public long accessTokenTtlSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }

    public long signupTokenTtlSeconds() {
        return properties.signupTokenTtl().toSeconds();
    }

    private String encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256)
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** 가입 토큰이 담고 있는 값. */
    public record SignupTokenPayload(SocialProvider provider, String providerUserId) {}
}
