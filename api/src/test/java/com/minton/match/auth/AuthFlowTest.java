package com.minton.match.auth;

import static com.minton.match.support.Api.ALL_TERMS;
import static com.minton.match.support.Api.bearer;

import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.StubSocialVerifier;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 카카오 가입과 로그인 (S01). */
@IntegrationTest
class AuthFlowTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    @Autowired
    private org.springframework.jdbc.core.simple.JdbcClient jdbcClient;

    @Test
    @DisplayName("처음 보는 카카오 계정이면 가입이 필요하다고 알린다")
    void firstLoginNeedsSignup() {
        Api.Json response = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1001"));

        org.assertj.core.api.Assertions.assertThat(response.string("result")).isEqualTo("SIGNUP_REQUIRED");
        org.assertj.core.api.Assertions.assertThat(response.string("signupToken")).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(response.body()).doesNotContainKey("tokens");
    }

    @Test
    @DisplayName("약관에 동의하면 회원이 만들어지고 프로필 입력이 남는다")
    void signupLeavesProfileRequired() {
        Api.Json signedUp = Api.signUp(client, "kakao-1002");

        org.assertj.core.api.Assertions.assertThat(signedUp.nested("member").string("status"))
                .isEqualTo("PROFILE_REQUIRED");
        org.assertj.core.api.Assertions.assertThat(signedUp.nested("member").string("nickname"))
                .isNull();
        org.assertj.core.api.Assertions.assertThat(signedUp.accessToken()).isNotBlank();
    }

    @Test
    @DisplayName("같은 카카오 계정으로 다시 로그인하면 같은 회원이다")
    void sameAccountSameMember() {
        Long first = Api.signUp(client, "kakao-1003").memberId();

        Api.Json again = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1003"));

        org.assertj.core.api.Assertions.assertThat(again.string("result")).isEqualTo("LOGIN");
        org.assertj.core.api.Assertions.assertThat(again.memberId()).isEqualTo(first);
    }

    @Test
    @DisplayName("제공사 토큰을 확인하지 못하면 로그인할 수 없다")
    void invalidSocialToken() {
        client.post()
                .uri("/api/v1/auth/social-login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("provider", "KAKAO", "providerAccessToken", "남의-토큰"))
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_SOCIAL_TOKEN");
    }

    @Test
    @DisplayName("아직 붙이지 않은 제공사로는 로그인할 수 없다")
    void providerNotSupported() {
        client.post()
                .uri("/api/v1/auth/social-login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("provider", "NAVER", "providerAccessToken", "아무거나"))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PROVIDER_NOT_SUPPORTED");
    }

    @Test
    @DisplayName("만 14세 이상을 확인하지 않으면 가입할 수 없다")
    void ageMustBeConfirmed() {
        String signupToken = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1004"))
                .string("signupToken");

        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("signupToken", signupToken, "ageConfirmed", false, "agreedTerms", ALL_TERMS))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("AGE_NOT_CONFIRMED");
    }

    @Test
    @DisplayName("이용약관에 동의하지 않으면 가입할 수 없다")
    void requiredTermsNeeded() {
        String signupToken = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1005"))
                .string("signupToken");

        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("signupToken", signupToken, "ageConfirmed", true, "agreedTerms", List.of()))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("TERMS_NOT_AGREED");
    }

    @Test
    @DisplayName("개인정보 처리방침은 동의받지 않으므로 보내면 거절한다")
    void privacyPolicyIsNotAConsentItem() {
        String signupToken = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1010"))
                .string("signupToken");

        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "signupToken",
                        signupToken,
                        "ageConfirmed",
                        true,
                        "agreedTerms",
                        List.of(Map.of("type", "PRIVACY_POLICY", "version", "2026-12-01"))))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("가입 요청으로는 선택 정보 동의를 받지 않는다")
    void signupRejectsOptionalInfoConsent() {
        String signupToken = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1014"))
                .string("signupToken");

        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "signupToken",
                        signupToken,
                        "ageConfirmed",
                        true,
                        "agreedTerms",
                        List.of(
                                Map.of("type", "TERMS_OF_SERVICE", "version", "2026-12-01"),
                                Map.of("type", "OPTIONAL_PROFILE_INFO", "version", "2026-12-01"))))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("가입 토큰이 올바르지 않으면 가입할 수 없다")
    void signupTokenMustBeValid() {
        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("signupToken", "만들어낸-토큰", "ageConfirmed", true, "agreedTerms", ALL_TERMS))
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SIGNUP_TOKEN_INVALID");
    }

    @Test
    @DisplayName("접근 토큰을 가입 토큰처럼 쓸 수 없다")
    void accessTokenIsNotSignupToken() {
        String accessToken = Api.signUp(client, "kakao-1006").accessToken();

        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("signupToken", accessToken, "ageConfirmed", true, "agreedTerms", ALL_TERMS))
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SIGNUP_TOKEN_INVALID");
    }

    @Test
    @DisplayName("갱신 토큰으로 새 토큰을 받고, 쓴 갱신 토큰은 다시 쓸 수 없다")
    void refreshTokenIsSingleUse() {
        String refreshToken = Api.signUp(client, "kakao-1007").refreshToken();

        client.post()
                .uri("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refreshToken", refreshToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.accessToken")
                .exists()
                .jsonPath("$.refreshToken")
                .value(newToken -> org.assertj.core.api.Assertions.assertThat(newToken)
                        .isNotEqualTo(refreshToken));

        client.post()
                .uri("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refreshToken", refreshToken))
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("REFRESH_TOKEN_INVALID");
    }

    @Test
    @DisplayName("로그아웃하면 갱신 토큰을 더 쓸 수 없다")
    void logoutRevokesRefreshToken() {
        Api.Json signedUp = Api.signUp(client, "kakao-1008");

        client.post()
                .uri("/api/v1/auth/logout")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .exchange()
                .expectStatus()
                .isNoContent();

        client.post()
                .uri("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refreshToken", signedUp.refreshToken()))
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    @DisplayName("같은 갱신 토큰을 동시에 보내면 하나만 성공하고 나머지는 401이다")
    void concurrentRefreshLeavesOneWinner() throws Exception {
        String refreshToken = Api.signUp(client, "kakao-1011").refreshToken();
        int attempts = 8;

        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(attempts);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return client.post()
                        .uri("/api/v1/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("refreshToken", refreshToken))
                        .exchange()
                        .returnResult(String.class)
                        .getStatus()
                        .value();
            }));
        }
        start.countDown();

        java.util.List<Integer> statuses = new java.util.ArrayList<>();
        for (java.util.concurrent.Future<Integer> result : results) {
            statuses.add(result.get(30, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();

        org.assertj.core.api.Assertions.assertThat(statuses).filteredOn(status -> status == 200)
                .hasSize(1);
        org.assertj.core.api.Assertions.assertThat(statuses)
                .describedAs("성공한 하나 말고는 모두 401이어야 한다. 교착 상태로 500이 나오면 안 된다")
                .allSatisfy(status -> org.assertj.core.api.Assertions.assertThat(status).isIn(200, 401));
    }

    @Test
    @DisplayName("행이 잠겨 있으면 기다리지 않고 곧바로 다시 보내 달라고 답한다")
    void lockedRowFailsFast() throws Exception {
        Api.Json signedUp = Api.signUp(client, "kakao-1015");
        Long memberId = signedUp.memberId();
        java.util.concurrent.CountDownLatch locked = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);

        // 다른 트랜잭션이 갱신 토큰 행을 잡고 놓지 않는 상황을 만든다.
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        pool.submit(() -> transactionTemplate.execute(status -> {
            jdbcClient
                    .sql("select id from refresh_token where member_id = :id for update")
                    .param("id", memberId)
                    .query()
                    .listOfRows();
            locked.countDown();
            try {
                release.await(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));

        org.assertj.core.api.Assertions.assertThat(
                        locked.await(15, java.util.concurrent.TimeUnit.SECONDS))
                .describedAs("다른 트랜잭션이 행을 잡을 때까지 기다린다")
                .isTrue();

        long startedAt = System.nanoTime();
        try {
            client.post()
                    .uri("/api/v1/auth/token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("refreshToken", signedUp.refreshToken()))
                    .exchange()
                    .expectStatus()
                    .isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("SERVICE_BUSY");
        } finally {
            release.countDown();
            pool.shutdown();
        }
        java.time.Duration elapsed = java.time.Duration.ofNanos(System.nanoTime() - startedAt);

        // MySQL의 기본 잠금 대기는 50초다. 기다렸다면 다시 하는 횟수만큼 곱해져 2분이 넘는다.
        org.assertj.core.api.Assertions.assertThat(elapsed)
                .describedAs("기다리지 않고 바로 실패해야 한다")
                .isLessThan(java.time.Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("프로필을 입력하기 전에는 프로필을 수정할 수 없다")
    void profileRequiredMemberCannotPatch() {
        Api.Json signedUp = Api.signUp(client, "kakao-1012");

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("skillLevel", "B"))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PROFILE_REQUIRED");
    }

    @Test
    @DisplayName("약관 판이 너무 길면 400이다")
    void termsVersionTooLong() {
        String signupToken = Api.socialLogin(client, StubSocialVerifier.tokenFor("kakao-1013"))
                .string("signupToken");

        client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "signupToken",
                        signupToken,
                        "ageConfirmed",
                        true,
                        "agreedTerms",
                        List.of(Map.of("type", "TERMS_OF_SERVICE", "version", "2026-12-01-너무-긴-판-이름입니다"))))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("JSON이 아닌 본문은 415로 막는다")
    void nonJsonBodyIsRejected() {
        client.post()
                .uri("/api/v1/auth/social-login")
                .contentType(MediaType.TEXT_PLAIN)
                .body("provider=KAKAO")
                .exchange()
                .expectStatus()
                .isEqualTo(org.springframework.http.HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    @DisplayName("토큰 없이 내 프로필을 볼 수 없다")
    void meNeedsToken() {
        client.get()
                .uri("/api/v1/members/me")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("UNAUTHORIZED");
    }

    @Test
    @DisplayName("프로필을 입력하기 전에는 조회와 프로필 입력 말고는 할 수 없다")
    void profileRequiredMemberIsLimited() {
        Api.Json signedUp = Api.signUp(client, "kakao-1009");

        // 모집 글 조회는 비회원도 되므로, 회원만 쓸 수 있는 주소로 확인한다
        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "PERSONAL"))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PROFILE_REQUIRED");

        client.get()
                .uri("/api/v1/members/me")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .exchange()
                .expectStatus()
                .isOk();
    }
}
