package com.minton.match.support;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 테스트에서 가입과 로그인을 짧게 쓰기 위한 도우미. */
public final class Api {

    /** 필수 약관 두 가지에 모두 동의한 값. */
    public static final List<Map<String, String>> ALL_TERMS = List.of(
            Map.of("type", "TERMS_OF_SERVICE", "version", "2026-12-01"),
            Map.of("type", "PRIVACY_POLICY", "version", "2026-12-01"));

    private Api() {}

    /** 소셜 로그인을 불러 응답 전체를 돌려준다. */
    public static Json socialLogin(RestTestClient client, String providerAccessToken) {
        return Json.of(client.post()
                .uri("/api/v1/auth/social-login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("provider", "KAKAO", "providerAccessToken", providerAccessToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody());
    }

    /** 약관 동의까지 마친 회원을 만든다. 프로필은 아직 없다. */
    public static Json signUp(RestTestClient client, String providerUserId) {
        Json login = socialLogin(client, StubSocialVerifier.tokenFor(providerUserId));
        return Json.of(client.post()
                .uri("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "signupToken", login.string("signupToken"),
                        "ageConfirmed", true,
                        "agreedTerms", ALL_TERMS))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody());
    }

    /** 가입과 프로필 입력까지 마친 회원을 만든다. */
    public static Json signUpActive(RestTestClient client, String providerUserId, String nickname) {
        Json signedUp = signUp(client, providerUserId);
        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", nickname,
                        "gender", "MALE",
                        "skillLevel", "D",
                        "areaCodes", List.of("11680")))
                .exchange()
                .expectStatus()
                .isOk();
        return signedUp;
    }

    public static void bearer(HttpHeaders headers, String accessToken) {
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    /** 응답 Map에서 값을 꺼내는 얇은 감싸개. */
    public record Json(Map<String, Object> body) {

        @SuppressWarnings("unchecked")
        static Json of(Map<?, ?> body) {
            return new Json((Map<String, Object>) body);
        }

        public String string(String key) {
            Object value = body.get(key);
            return value == null ? null : String.valueOf(value);
        }

        @SuppressWarnings("unchecked")
        public Json nested(String key) {
            return new Json((Map<String, Object>) body.get(key));
        }

        public String accessToken() {
            return nested("tokens").string("accessToken");
        }

        public String refreshToken() {
            return nested("tokens").string("refreshToken");
        }

        public Long memberId() {
            return Long.valueOf(nested("member").string("memberId"));
        }
    }
}
