package com.minton.match.common.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minton.match.auth.service.AuthTokenProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** 저장소에 공개된 서명 열쇠가 운영에서 쓰이지 않도록 막는지 본다. */
class JwtConfigTest {

    private static final String PUBLIC_LOCAL_SECRET = "local-only-development-signing-key-32bytes";
    private static final String REAL_SECRET = "운영에서만 쓰는 충분히 긴 서명 열쇠 값입니다";

    @Test
    @DisplayName("공개된 개발용 열쇠로는 운영 프로필에서 뜨지 않는다")
    void publicSecretIsRejectedOutsideDevelopment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");

        assertThatThrownBy(() -> new JwtConfig(properties(PUBLIC_LOCAL_SECRET), environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("저장소에 공개된 개발용 값");
    }

    @Test
    @DisplayName("프로필을 주지 않아도 공개된 열쇠는 막는다")
    void publicSecretIsRejectedWithoutProfile() {
        assertThatThrownBy(() -> new JwtConfig(properties(PUBLIC_LOCAL_SECRET), new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("local 프로필에서는 공개된 열쇠를 써도 된다")
    void publicSecretIsAllowedInLocal() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("local");

        assertThatCode(() -> new JwtConfig(properties(PUBLIC_LOCAL_SECRET), environment))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("운영 프로필이어도 제 열쇠면 뜬다")
    void realSecretIsAllowedInProd() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");

        assertThatCode(() -> new JwtConfig(properties(REAL_SECRET), environment))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("열쇠가 짧으면 뜨지 않는다")
    void shortSecretIsRejected() {
        assertThatThrownBy(() -> new JwtConfig(properties("짧음"), new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32바이트 이상");
    }

    private AuthTokenProperties properties(String secret) {
        return new AuthTokenProperties(secret, null, null, null);
    }
}
