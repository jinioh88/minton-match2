package com.minton.match.common.config;

import com.minton.match.auth.service.AuthTokenProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * 서비스가 직접 발급하는 토큰의 서명 설정.
 *
 * <p>서버가 하나뿐이라 대칭 열쇠(HS256)로 서명한다. 열쇠는 운영에서 환경 변수로 받는다.
 */
@Configuration
public class JwtConfig {

    private static final int MIN_SECRET_BYTES = 32;

    /**
     * 저장소에 적혀 있어 누구나 볼 수 있는 열쇠.
     *
     * <p>이 값으로 서명하면 아무나 토큰을 위조할 수 있다. 개발과 테스트 밖에서는 쓰지 못하게 막는다.
     */
    private static final Set<String> PUBLIC_SECRETS = Set.of(
            "local-only-development-signing-key-32bytes", "test-only-signing-key-must-be-32-bytes-long");

    /** 공개된 열쇠를 써도 되는 프로필. */
    private static final List<String> DEVELOPMENT_PROFILES = List.of("local", "test");

    private final SecretKeySpec secretKey;

    public JwtConfig(AuthTokenProperties properties, Environment environment) {
        String secret = properties.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "auth.token.secret이 없거나 짧다. " + MIN_SECRET_BYTES + "바이트 이상이어야 한다");
        }
        if (PUBLIC_SECRETS.contains(secret) && !isDevelopment(environment)) {
            throw new IllegalStateException(
                    "auth.token.secret이 저장소에 공개된 개발용 값이다. 이 값으로는 local, test 프로필에서만 띄울 수 있다. "
                            + "AUTH_TOKEN_SECRET 환경 변수에 새 값을 넣어야 한다 (예: openssl rand -base64 48)");
        }
        this.secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
    }

    /** 만료 판정도 서비스와 같은 시계를 쓴다. 테스트에서 시각을 고정해도 어긋나지 않는다. */
    @Bean
    JwtDecoder jwtDecoder(Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator();
        timestampValidator.setClock(clock);
        decoder.setJwtValidator(timestampValidator);
        return decoder;
    }

    private static boolean isDevelopment(Environment environment) {
        return DEVELOPMENT_PROFILES.stream().anyMatch(environment::matchesProfiles);
    }
}
