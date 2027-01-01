package com.minton.match.support;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 테스트에서 가입과 로그인을 짧게 쓰기 위한 도우미. */
public final class Api {

    /**
     * 필수 약관에 동의한 값.
     *
     * <p>가입에 필요한 것은 이용약관 하나다. 개인정보 처리방침은 동의받지 않고 안내만 한다(L3). 판은 문서의 시행일을 적는다.
     */
    public static final List<Map<String, String>> ALL_TERMS =
            List.of(Map.of("type", "TERMS_OF_SERVICE", "version", "2026-12-01"));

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

    /**
     * 가입과 프로필 입력까지 마친 회원을 만든다.
     *
     * <p>돌려주는 {@code accessToken}은 프로필을 마친 뒤 새로 받은 것이다. 가입 직후 토큰에는 아직 {@code PROFILE_REQUIRED}가
     * 들어 있어 그대로 쓰면 안 된다.
     */
    public static Json signUpActive(RestTestClient client, String providerUserId, String nickname) {
        return signUpActive(client, providerUserId, nickname, "MALE", "D");
    }

    /** 성별과 급수를 정해 가입까지 마친 회원을 만든다. 모집 글의 성별 조건과 내 자리 표시를 볼 때 쓴다. */
    public static Json signUpActive(
            RestTestClient client, String providerUserId, String nickname, String gender, String skillLevel) {
        Json signedUp = signUp(client, providerUserId);
        Json completed = Json.of(client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", nickname,
                        "gender", gender,
                        "skillLevel", skillLevel,
                        "areaCodes", List.of("11680")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody());
        return signedUp.withAccessToken(completed.string("accessToken"));
    }

    /**
     * 갱신 토큰으로 새 접근 토큰을 받는다.
     *
     * <p>테스트에서 시계를 앞으로 옮기면 접근 토큰도 만료된다(같은 시계를 쓴다). 옮긴 뒤 이것으로 새 토큰을 받는다. 갱신 토큰은 30일이라
     * 며칠 옮겨도 살아 있다.
     *
     * <p><b>갱신 토큰은 한 번 쓰면 버려진다.</b> 두 번 옮겨야 하면 돌려받은 갱신 토큰으로 이어서 받는다.
     */
    public static Tokens refresh(RestTestClient client, String refreshToken) {
        Map<?, ?> body = client.post()
                .uri("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refreshToken", refreshToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        return new Tokens(
                String.valueOf(body.get("accessToken")), String.valueOf(body.get("refreshToken")));
    }

    /** 재발급받은 토큰 한 쌍. */
    public record Tokens(String accessToken, String refreshToken) {}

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

        /** 접근 토큰만 바꾼 새 묶음. 프로필을 마친 뒤 받은 토큰으로 갈아끼울 때 쓴다. */
        public Json withAccessToken(String accessToken) {
            Map<String, Object> copy = new java.util.HashMap<>(body);
            Map<String, Object> tokens = new java.util.HashMap<>(nested("tokens").body());
            tokens.put("accessToken", accessToken);
            copy.put("tokens", tokens);
            return new Json(copy);
        }
    }
}
