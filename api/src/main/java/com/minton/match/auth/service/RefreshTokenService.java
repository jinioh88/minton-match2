package com.minton.match.auth.service;

import com.minton.match.auth.domain.RefreshToken;
import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.auth.repository.RefreshTokenRepository;
import com.minton.match.common.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 갱신 토큰을 발급하고 바꾼다(ADR 0003).
 *
 * <p>토큰 값은 저장하지 않고 SHA-256 해시만 남긴다. 한 번 쓰면 지우므로 같은 토큰을 두 번 쓸 수 없다.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthTokenProperties properties;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, AuthTokenProperties properties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.properties = properties;
    }

    /** 새 갱신 토큰을 발급한다. 돌려주는 값은 이때 한 번만 볼 수 있다. */
    @Transactional
    public String issue(Long memberId, Instant now) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokenRepository.save(
                RefreshToken.issue(memberId, hash(token), now, now.plus(properties.refreshTokenTtl())));
        return token;
    }

    /**
     * 받은 토큰을 버리고 어느 회원의 것이었는지 알려준다.
     *
     * @throws BusinessException 없거나 만료된 토큰일 때
     */
    @Transactional
    public Long consume(String token, Instant now) {
        String tokenHash = hash(token);
        RefreshToken stored;
        try {
            stored = refreshTokenRepository
                    .findByTokenHashForUpdate(tokenHash)
                    .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "없는 갱신 토큰"));
        } catch (CannotAcquireLockException e) {
            // 같은 토큰을 두고 다투다 데이터베이스가 한쪽을 물린 것이다. 어느 쪽이든 이 토큰은 이미 쓰이는 중이다.
            log.warn("갱신 토큰 잠금을 잡지 못했다. 이미 쓰이는 중으로 본다");
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "잠금 경합");
        }

        // 같은 토큰으로 동시에 들어오면 먼저 지운 쪽만 1을 받는다. 나머지는 이미 쓰인 토큰이다.
        if (refreshTokenRepository.deleteByTokenHash(tokenHash) == 0) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "이미 쓰인 갱신 토큰");
        }
        if (stored.isExpiredAt(now)) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "만료된 갱신 토큰");
        }
        return stored.memberId();
    }

    /** 로그아웃. 토큰이 이미 없어도 조용히 넘어간다. */
    @Transactional
    public void revoke(String token) {
        refreshTokenRepository.deleteByTokenHash(hash(token));
    }

    @Transactional
    public void revokeAll(Long memberId) {
        refreshTokenRepository.deleteAllByMemberId(memberId);
    }

    public long refreshTokenTtlSeconds() {
        return properties.refreshTokenTtl().toSeconds();
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없다", e);
        }
    }
}
