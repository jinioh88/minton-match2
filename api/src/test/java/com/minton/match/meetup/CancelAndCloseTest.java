package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.meetup.service.ApplicationService;
import com.minton.match.meetup.service.MeetupService;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 참가 취소와 모집 글 마감·취소 (S10, S11, T51~T54, T58-2). */
@IntegrationTest
class CancelAndCloseTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private MeetupService meetupService;

    @Autowired
    private ApplicationService applicationService;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("참가를 취소하면 자리가 다시 열린다")
    void cancelParticipation() {
        String hostToken = Api.signUpActive(client, "kakao-8001", "참가취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1)));
        });
        String token = Api.signUpActive(client, "kakao-8002", "참가취소회원").accessToken();
        Meetups.join(client, hostToken, token, meetupId);

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("CANCELED")
                .jsonPath("$.lateCancellation")
                .isEqualTo(false)
                .jsonPath("$.seatsLeft")
                .isEqualTo(1);

        // 자리가 다시 열려 다른 사람이 신청할 수 있다
        String other = Api.signUpActive(client, "kakao-8003", "빈자리회원").accessToken();
        Meetups.apply(client, other, meetupId);
    }

    @Test
    @DisplayName("시작 24시간 전부터의 취소는 늦은 취소로 기록된다")
    void lateCancellation() {
        String hostToken = Api.signUpActive(client, "kakao-8004", "늦은취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        Api.Json member = Api.signUpActive(client, "kakao-8005", "늦은취소회원");
        Meetups.join(client, hostToken, member.accessToken(), meetupId);

        // 시작 12시간 전으로 옮긴다 (시작은 2026-12-30T05:00:00Z)
        clock.set(Instant.parse("2026-12-29T17:00:00Z"));
        String token = Api.refresh(client, member.refreshToken()).accessToken();

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.lateCancellation")
                .isEqualTo(true);
    }

    @Test
    @DisplayName("시작 시각부터는 참가를 취소할 수 없다")
    void cannotCancelAfterStart() {
        String hostToken = Api.signUpActive(client, "kakao-8006", "시작후취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        Api.Json member = Api.signUpActive(client, "kakao-8007", "시작후취소회원");
        Meetups.join(client, hostToken, member.accessToken(), meetupId);

        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        String token = Api.refresh(client, member.refreshToken()).accessToken();

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_ALREADY_STARTED");
    }

    @Test
    @DisplayName("참가하고 있지 않으면 취소할 수 없다")
    void cancelWithoutParticipation() {
        String hostToken = Api.signUpActive(client, "kakao-8008", "참가없음주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-8009", "참가없음회원").accessToken();

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PARTICIPATION_NOT_FOUND");
    }

    @Test
    @DisplayName("마감하면 새 신청은 못 받지만 받아 둔 신청은 승인할 수 있다")
    void close() {
        String hostToken = Api.signUpActive(client, "kakao-8010", "마감글주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String applicant = Api.signUpActive(client, "kakao-8011", "마감전신청").accessToken();
        Long applicationId = Meetups.apply(client, applicant, meetupId);

        client.post()
                .uri("/api/v1/meetups/{id}/close", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("CLOSED");

        // 새 신청은 막힌다
        String late = Api.signUpActive(client, "kakao-8012", "마감후신청").accessToken();
        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, late))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_NOT_OPEN");

        // 받아 둔 신청은 승인된다 (D42)
        Meetups.approve(client, hostToken, applicationId);

        // 두 번 마감할 수 없다
        client.post()
                .uri("/api/v1/meetups/{id}/close", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_NOT_OPEN");
    }

    @Test
    @DisplayName("글을 취소하면 기다리는 신청과 참가가 함께 정리된다")
    void cancelMeetup() {
        String hostToken = Api.signUpActive(client, "kakao-8013", "글취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String joined = Api.signUpActive(client, "kakao-8014", "글취소참가").accessToken();
        String pending = Api.signUpActive(client, "kakao-8015", "글취소대기").accessToken();
        Meetups.join(client, hostToken, joined, meetupId);
        Meetups.apply(client, pending, meetupId);

        client.post()
                .uri("/api/v1/meetups/{id}/cancel", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("CANCELED")
                .jsonPath("$.canceledApplicationCount")
                .isEqualTo(1)
                .jsonPath("$.canceledParticipantCount")
                .isEqualTo(1);

        // 참가자에게는 주최자가 취소했다고 보인다. 승인된 신청은 APPROVED로 남는다 (app R7)
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, joined))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("CANCELED")
                .jsonPath("$.myParticipation.status")
                .isEqualTo("CANCELED_BY_HOST")
                .jsonPath("$.myApplication.status")
                .isEqualTo("APPROVED")
                // 취소된 글에서는 설명과 주최자가 빠지고 구성은 비어 있다 (D31)
                .jsonPath("$.host")
                .doesNotExist()
                .jsonPath("$.composition.length()")
                .isEqualTo(0);

        // 기다리던 신청자에게도 보인다
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, pending))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myApplication.status")
                .isEqualTo("CANCELED_BY_HOST");

        // 두 번 취소할 수 없다
        client.post()
                .uri("/api/v1/meetups/{id}/cancel", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_ALREADY_CANCELED");
    }

    @Test
    @DisplayName("시작 시각부터는 주최자도 글을 취소할 수 없다")
    void cannotCancelMeetupAfterStart() {
        Api.Json host = Api.signUpActive(client, "kakao-8016", "시작후글취소");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));

        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        String hostToken = Api.refresh(client, host.refreshToken()).accessToken();

        client.post()
                .uri("/api/v1/meetups/{id}/cancel", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_ALREADY_STARTED");
    }

    @Test
    @DisplayName("시작 시각이 지나면 기다리던 신청이 만료된다")
    void expirePendingApplications() {
        Api.Json host = Api.signUpActive(client, "kakao-8019", "만료주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));
        Api.Json member = Api.signUpActive(client, "kakao-8020", "만료신청");
        Meetups.apply(client, member.accessToken(), meetupId);

        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        // 자동 마감과 함께 도는 작업이다
        meetupService.closeStartedMeetups();
        assertThat(applicationService.expirePendingApplications()).isGreaterThanOrEqualTo(1);

        // 시작은 했지만 끝나지 않았으므로 아직 예정된 모임이다 (D52)
        String token = Api.refresh(client, member.refreshToken()).accessToken();
        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items[0].myApplication.status")
                .isEqualTo("EXPIRED");
    }

    @Test
    @DisplayName("만료 처리는 기다리는 신청만 건드린다")
    void expireOnlyTouchesPending() {
        Api.Json host = Api.signUpActive(client, "kakao-8021", "만료범위주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));
        Api.Json approved = Api.signUpActive(client, "kakao-8022", "만료범위승인");
        Api.Json canceled = Api.signUpActive(client, "kakao-8023", "만료범위취소");
        Meetups.join(client, host.accessToken(), approved.accessToken(), meetupId);
        Meetups.apply(client, canceled.accessToken(), meetupId);
        client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, canceled.accessToken()))
                .exchange()
                .expectStatus()
                .isNoContent();

        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        applicationService.expirePendingApplications();

        // 승인된 신청은 그대로 APPROVED여야 한다. 읽고 덮어쓰면 EXPIRED로 바뀐다
        String token = Api.refresh(client, approved.refreshToken()).accessToken();
        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items[0].myApplication.status")
                .isEqualTo("APPROVED")
                .jsonPath("$.items[0].myParticipation.status")
                .isEqualTo("JOINED");

        // 취소한 신청도 그대로다
        String canceledToken = Api.refresh(client, canceled.refreshToken()).accessToken();
        client.get()
                .uri("/api/v1/members/me/meetups")
                .headers(headers -> bearer(headers, canceledToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items[0].myApplication.status")
                .isEqualTo("CANCELED");
    }

    @Test
    @DisplayName("배치가 돌기 전에도 시작한 글의 신청은 승인할 수 없다")
    void cannotApproveAfterStart() {
        Api.Json host = Api.signUpActive(client, "kakao-8017", "시작후승인주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-8018", "시작후승인신청").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        // 시계만 넘기고 자동 마감 배치는 돌리지 않는다
        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        String hostToken = Api.refresh(client, host.refreshToken()).accessToken();

        client.post()
                .uri("/api/v1/applications/{id}/approve", applicationId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_ALREADY_STARTED");
    }
}
