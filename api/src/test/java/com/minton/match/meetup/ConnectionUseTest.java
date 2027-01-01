package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 요청 하나가 <b>데이터베이스 연결을 한 번에 하나만</b> 쓰는지 본다.
 *
 * <p><b>왜 필요한가.</b> 트랜잭션 안에서 {@code REQUIRES_NEW}로 다른 트랜잭션을 열면 연결을 둘 쥔다. 동시
 * 요청이 풀 크기를 넘는 순간 <b>모두 첫 연결을 쥔 채 두 번째를 기다려</b> 서로를 막고, 30초 뒤 전부 실패한다.
 * 그동안 다른 API도 연결을 얻지 못한다. 2027-01-01에 app 세션이 서로 다른 글 20개를 동시에 승인해 재현했다
 * (20건 모두 500, 30.1초).
 *
 * <p>풀을 <b>하나로</b> 줄여 두면 연결을 둘 쥐려는 순간 바로 걸린다. 기다리는 시간도 2초로 줄여, 막히면 30초가
 * 아니라 곧바로 실패하게 했다. 이 테스트는 요청을 하나씩만 보내므로 풀이 하나여도 충분하다.
 */
@IntegrationTest
@TestPropertySource(
        properties = {
            "spring.datasource.hikari.maximum-pool-size=1",
            "spring.datasource.hikari.connection-timeout=2000"
        })
class ConnectionUseTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("신청과 승인, 거절이 연결을 하나씩만 쓴다")
    void writesUseOneConnection() {
        String hostToken = Api.signUpActive(client, "kakao-9301", "연결주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));

        String approved = Api.signUpActive(client, "kakao-9302", "연결승인").accessToken();
        Long toApprove = Meetups.apply(client, approved, meetupId);
        Meetups.approve(client, hostToken, toApprove);

        String rejected = Api.signUpActive(client, "kakao-9303", "연결거절").accessToken();
        Long toReject = Meetups.apply(client, rejected, meetupId);
        client.post()
                .uri("/api/v1/applications/{id}/reject", toReject)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("참가 취소와 마감, 글 취소가 연결을 하나씩만 쓴다")
    void cancellationsUseOneConnection() {
        String hostToken = Api.signUpActive(client, "kakao-9304", "연결취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9305", "연결취소회원").accessToken();
        Meetups.join(client, hostToken, token, meetupId);

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk();
        client.post()
                .uri("/api/v1/meetups/{id}/close", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();

        Long canceling = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "연결취소체육관");
        });
        client.post()
                .uri("/api/v1/meetups/{id}/cancel", canceling)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("조회도 연결을 하나씩만 쓴다")
    void readsUseOneConnection() {
        String hostToken = Api.signUpActive(client, "kakao-9306", "연결조회주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9307", "연결조회회원").accessToken();
        Meetups.apply(client, token, meetupId);

        for (String uri : java.util.List.of(
                "/api/v1/meetups?areaCodes=11545",
                "/api/v1/meetups/" + meetupId,
                "/api/v1/meetups/" + meetupId + "/applications",
                "/api/v1/meetups/" + meetupId + "/participants",
                "/api/v1/members/me/meetups")) {
            client.get()
                    .uri(uri)
                    .headers(headers -> bearer(headers, hostToken))
                    .exchange()
                    .expectStatus()
                    .isOk();
        }

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myApplication.status")
                .isEqualTo("PENDING");
    }

    /** 본문이 없는 요청도 같은 길을 탄다. */
    @Test
    @DisplayName("한마디 없는 신청도 연결을 하나만 쓴다")
    void applyWithoutBody() {
        String hostToken = Api.signUpActive(client, "kakao-9308", "연결본문주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9309", "연결본문회원").accessToken();

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isCreated();
    }
}
