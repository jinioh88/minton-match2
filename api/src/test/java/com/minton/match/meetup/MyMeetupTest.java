package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 내 모임 (S12, T55, T56). */
@IntegrationTest
class MyMeetupTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("내가 올린 모임에는 승인할 신청 수가 보이고 역할은 HOST뿐이다")
    void hostedMeetups() {
        String hostToken = Api.signUpActive(client, "kakao-9001", "내모임주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String applicant = Api.signUpActive(client, "kakao-9002", "내모임신청").accessToken();
        Meetups.apply(client, applicant, meetupId);

        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].meetup.meetupId")
                .isEqualTo(meetupId)
                // 주최자는 자기 모임에서 HOST만 가진다 (D55)
                .jsonPath("$.items[0].roles")
                .isEqualTo(java.util.List.of("HOST"))
                .jsonPath("$.items[0].pendingApplicationCount")
                .isEqualTo(1)
                .jsonPath("$.items[0].myApplication")
                .doesNotExist();
    }

    @Test
    @DisplayName("신청한 모임과 참가한 모임이 역할과 상태로 구분된다")
    void appliedAndJoined() {
        String hostToken = Api.signUpActive(client, "kakao-9003", "역할주최").accessToken();
        Long pendingMeetup = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        Long joinedMeetup = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "참가한체육관");
            request.put("startAt", "2026-12-31T05:00:00Z");
            request.put("endAt", "2026-12-31T08:00:00Z");
        });
        String token = Api.signUpActive(client, "kakao-9004", "역할회원").accessToken();
        Meetups.apply(client, token, pendingMeetup);
        Meetups.join(client, hostToken, token, joinedMeetup);

        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(2)
                // 시작이 이른 순서다
                .jsonPath("$.items[0].meetup.meetupId")
                .isEqualTo(pendingMeetup)
                .jsonPath("$.items[0].roles")
                .isEqualTo(java.util.List.of("APPLICANT"))
                .jsonPath("$.items[0].myApplication.status")
                .isEqualTo("PENDING")
                .jsonPath("$.items[1].meetup.meetupId")
                .isEqualTo(joinedMeetup)
                .jsonPath("$.items[1].roles.length()")
                .isEqualTo(2)
                .jsonPath("$.items[1].myParticipation.status")
                .isEqualTo("JOINED");

        // 역할로 거를 수 있다
        client.get()
                .uri("/api/v1/members/me/meetups?role=PARTICIPANT")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].meetup.meetupId")
                .isEqualTo(joinedMeetup);
    }

    @Test
    @DisplayName("예정과 지난 모임은 종료 시각으로 가른다")
    void upcomingAndPast() {
        Api.Json host = Api.signUpActive(client, "kakao-9005", "지난모임주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));

        // 시작했지만 끝나지 않았다 (시작 05:00, 종료 08:00)
        clock.set(Instant.parse("2026-12-30T06:00:00Z"));
        Api.Tokens during = Api.refresh(client, host.refreshToken());
        String token = during.accessToken();
        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                // 진행 중인 모임은 예정에 들어간다 (D52)
                .jsonPath("$.items.length()")
                .isEqualTo(1);

        // 종료 시각이 지났다
        // 갱신 토큰은 한 번 쓰면 버려지므로 방금 받은 것으로 이어 받는다
        clock.set(Instant.parse("2026-12-30T09:00:00Z"));
        String later = Api.refresh(client, during.refreshToken()).accessToken();
        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, later))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(0);

        client.get()
                .uri("/api/v1/members/me/meetups?when=PAST")
                .headers(headers -> bearer(headers, later))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].meetup.meetupId")
                .isEqualTo(meetupId);
    }

    @Test
    @DisplayName("취소하고 다시 신청해도 한 모임은 한 번만 나온다")
    void appliedAgainShowsOnce() {
        String hostToken = Api.signUpActive(client, "kakao-9006", "재신청주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9007", "재신청회원").accessToken();
        Meetups.join(client, hostToken, token, meetupId);

        // 참가를 취소하고 다시 신청한다
        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk();
        Meetups.apply(client, token, meetupId);

        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                // 가장 최근 기록만 담는다. 화면은 신청이 APPROVED가 아니므로 신청 상태를 보여준다 (app R7)
                .jsonPath("$.items[0].myApplication.status")
                .isEqualTo("PENDING")
                .jsonPath("$.items[0].myParticipation.status")
                .isEqualTo("CANCELED");
    }

    @Test
    @DisplayName("토큰이 없으면 내 모임을 볼 수 없다")
    void requiresToken() {
        client.get()
                .uri("/api/v1/members/me/meetups")
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    @DisplayName("거절당한 모임도 상태와 함께 나온다")
    void rejected() {
        String hostToken = Api.signUpActive(client, "kakao-9008", "거절내모임주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9009", "거절내모임").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        client.post()
                .uri("/api/v1/applications/{id}/reject", applicationId)
                .headers(headers -> bearer(headers, hostToken))
                .contentType(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus()
                .isOk();

        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].myApplication.status")
                .isEqualTo("REJECTED");
    }
}
