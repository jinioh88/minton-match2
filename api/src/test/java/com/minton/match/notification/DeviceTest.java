package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;

import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 푸시 받을 기기 등록과 삭제 (S13, T72). */
@IntegrationTest
class DeviceTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("처음 등록하면 201, 같은 설치 ID를 다시 보내면 200이다")
    void registerAndRefresh() {
        String token = Api.signUpActive(client, "kakao-9701", "기기등록").accessToken();

        register(token, "fid-9701", "ANDROID").expectStatus().isCreated();
        // 앱은 켤 때마다 보내도 된다
        register(token, "fid-9701", "ANDROID").expectStatus().isOk();
    }

    @Test
    @DisplayName("같은 기기를 다른 회원이 등록하면 앞사람의 등록이 사라진다")
    void oneDeviceBelongsToOneMember() {
        String first = Api.signUpActive(client, "kakao-9702", "앞사람").accessToken();
        String second = Api.signUpActive(client, "kakao-9703", "뒷사람").accessToken();

        register(first, "fid-9702", "ANDROID").expectStatus().isCreated();
        // 같은 기기에 다른 계정으로 로그인한 경우다. 행을 새로 만들지 않고 주인을 옮긴다
        register(second, "fid-9702", "ANDROID").expectStatus().isOk();

        // 앞사람이 다시 보내면 새로 등록되는 것이 아니라 또 주인이 옮겨진다
        register(first, "fid-9702", "ANDROID").expectStatus().isOk();
    }

    @Test
    @DisplayName("로그아웃하면 그 뒤의 등록은 LOGGED_OUT이다")
    void cannotRegisterAfterLogout() {
        Api.Json member = Api.signUpActive(client, "kakao-9704", "로그아웃기기");
        String token = member.accessToken();
        register(token, "fid-9704", "ANDROID").expectStatus().isCreated();

        // 시계를 1초 옮겨 로그아웃이 토큰 발급보다 뒤가 되게 한다. JWT의 발급 시각은 초 단위다
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(1));
        client.post()
                .uri("/api/v1/auth/logout")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isNoContent();

        // 접근 토큰은 아직 살아 있지만 로그아웃보다 먼저 발급된 것이라 받지 않는다
        register(token, "fid-9704", "ANDROID")
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("LOGGED_OUT");
    }

    @Test
    @DisplayName("로그아웃하고 다른 기기에서 다시 로그인해도 옛 토큰은 막힌다")
    void reLoginDoesNotReopenOldToken() {
        Api.Json member = Api.signUpActive(client, "kakao-9705", "다시로그인");
        String oldToken = member.accessToken();

        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(1));
        client.post()
                .uri("/api/v1/auth/logout")
                .headers(headers -> bearer(headers, oldToken))
                .exchange()
                .expectStatus()
                .isNoContent();

        // 새 휴대전화에서 다시 로그인한다. 유효한 갱신 토큰이 다시 생긴다
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(2));
        String newToken = Api.socialLogin(client, com.minton.match.support.StubSocialVerifier.tokenFor("kakao-9705"))
                .accessToken();
        register(newToken, "fid-9705-new", "ANDROID").expectStatus().isCreated();

        // 옛 휴대전화의 토큰은 여전히 막힌다. 갱신 토큰이 있는지만 봤다면 여기서 뚫렸다 (app R13 ①)
        register(oldToken, "fid-9705-old", "ANDROID")
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("LOGGED_OUT");
    }

    @Test
    @DisplayName("로그아웃하면 그 회원의 기기가 모두 지워진다")
    void logoutForgetsAllDevices() {
        Api.Json member = Api.signUpActive(client, "kakao-9706", "기기삭제");
        register(member.accessToken(), "fid-9706-a", "ANDROID").expectStatus().isCreated();
        register(member.accessToken(), "fid-9706-b", "IOS").expectStatus().isCreated();

        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(1));
        client.post()
                .uri("/api/v1/auth/logout")
                .headers(headers -> bearer(headers, member.accessToken()))
                .exchange()
                .expectStatus()
                .isNoContent();

        // 다시 로그인하면 기기가 없으므로 처음 등록이 된다
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(2));
        String token = Api.socialLogin(client, com.minton.match.support.StubSocialVerifier.tokenFor("kakao-9706"))
                .accessToken();
        register(token, "fid-9706-a", "ANDROID").expectStatus().isCreated();
    }

    @Test
    @DisplayName("기기 등록은 토큰 없이 지울 수 있고, 없는 등록도 204다")
    void unregisterWithoutToken() {
        String token = Api.signUpActive(client, "kakao-9707", "등록지우기").accessToken();
        register(token, "fid-9707", "ANDROID").expectStatus().isCreated();

        // 로그인이 풀린 기기도 부를 수 있어야 한다 (app R11 ④)
        unregister("fid-9707").expectStatus().isNoContent();
        // 여러 번 불러도 같다
        unregister("fid-9707").expectStatus().isNoContent();
        unregister("fid-없는것").expectStatus().isNoContent();

        // 지운 뒤에는 처음 등록이 된다
        register(token, "fid-9707", "ANDROID").expectStatus().isCreated();
    }

    @Test
    @DisplayName("설치 ID나 운영체제를 빠뜨리면 400이다")
    void rejectsMissingFields() {
        String token = Api.signUpActive(client, "kakao-9708", "빠진값").accessToken();

        Map<String, Object> noPlatform = new HashMap<>();
        noPlatform.put("installationId", "fid-9708");
        client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(noPlatform)
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");

        register(token, "   ", "ANDROID").expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("토큰이 없으면 등록할 수 없다")
    void registerNeedsToken() {
        client.post()
                .uri("/api/v1/members/me/devices")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", "fid-9709", "platform", "ANDROID"))
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    @DisplayName("기기는 10개까지 남고 오래된 것부터 지워진다")
    void keepsTenDevices() {
        Api.Json member = Api.signUpActive(client, "kakao-9710", "기기열개");
        for (int index = 0; index < 11; index++) {
            // 갱신 시각으로 차례를 가리므로 1초씩 옮긴다
            clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(index));
            register(member.accessToken(), "fid-9710-" + index, "ANDROID")
                    .expectStatus()
                    .isCreated();
        }

        // 가장 오래된 것이 지워졌으므로 다시 보내면 처음 등록이 된다
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(20));
        register(member.accessToken(), "fid-9710-0", "ANDROID").expectStatus().isCreated();
        // 최근 것은 남아 있어 갱신이 된다
        register(member.accessToken(), "fid-9710-10", "ANDROID").expectStatus().isOk();
    }

    private RestTestClient.ResponseSpec register(String token, String installationId, String platform) {
        return client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", installationId, "platform", platform))
                .exchange();
    }

    private RestTestClient.ResponseSpec unregister(String installationId) {
        return client.post()
                .uri("/api/v1/devices/unregister")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", installationId))
                .exchange();
    }
}
