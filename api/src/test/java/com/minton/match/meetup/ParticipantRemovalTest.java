package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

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

/**
 * 참가자 내보내기 (C11, N4, N5, T68~T71).
 *
 * <p>테스트를 한 동네(강동구)에 모은다.
 */
@IntegrationTest
class ParticipantRemovalTest {

    private static final String AREA = "11740";

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("내보내면 자리가 다시 열리고 이유가 남는다")
    void removesParticipant() {
        String hostToken = Api.signUpActive(client, "kakao-9501", "내보내주최").accessToken();
        Long meetupId = openMeetup(hostToken, 1);
        String member = Api.signUpActive(client, "kakao-9502", "내보내질회원").accessToken();
        Meetups.join(client, hostToken, member, meetupId);
        Long participantId = firstParticipantId(meetupId, hostToken);

        remove(participantId, hostToken, "PLAN_CHANGED")
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("REMOVED_BY_HOST")
                .jsonPath("$.reason")
                .isEqualTo("PLAN_CHANGED")
                .jsonPath("$.seatsLeft")
                .isEqualTo(1);

        // 자리가 다시 열려 다른 사람이 신청할 수 있다
        String other = Api.signUpActive(client, "kakao-9503", "빈자리들어옴").accessToken();
        Meetups.apply(client, other, meetupId);
    }

    @Test
    @DisplayName("내보내진 사람은 상태와 이유를 보고 다시 신청할 수 없다")
    void removedMemberSeesReasonAndCannotReapply() {
        String hostToken = Api.signUpActive(client, "kakao-9504", "내보낸뒤재신청주최").accessToken();
        Long meetupId = openMeetup(hostToken, 2);
        Api.Json member = Api.signUpActive(client, "kakao-9505", "재신청막힘");
        Meetups.join(client, hostToken, member.accessToken(), meetupId);
        Long participantId = firstParticipantId(meetupId, hostToken);
        remove(participantId, hostToken, "SKILL_MISMATCH").expectStatus().isOk();

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, member.accessToken()))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myParticipation.status")
                .isEqualTo("REMOVED_BY_HOST")
                // N4: 내보내진 사람에게도 고른 이유를 보여준다
                .jsonPath("$.myParticipation.removalReason")
                .isEqualTo("SKILL_MISMATCH")
                // 늦은 취소로 기록되지 않는다 (C11)
                .jsonPath("$.myParticipation.lateCancellation")
                .isEqualTo(false)
                .jsonPath("$.myEligibility.applicable")
                .isEqualTo(false)
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("REMOVED_BY_HOST");

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, member.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("REMOVED_BY_HOST");
    }

    @Test
    @DisplayName("참가자 보기에 내보낸 사람과 이유가 함께 온다")
    void participantListIncludesRemoved() {
        String hostToken = Api.signUpActive(client, "kakao-9506", "목록주최").accessToken();
        Long meetupId = openMeetup(hostToken, 3);
        String stays = Api.signUpActive(client, "kakao-9507", "남는회원").accessToken();
        String removed = Api.signUpActive(client, "kakao-9508", "나가는회원").accessToken();
        Meetups.join(client, hostToken, stays, meetupId);
        Meetups.join(client, hostToken, removed, meetupId);

        Long removedId = participantIdOf(meetupId, hostToken, "나가는회원");
        remove(removedId, hostToken, "NO_CONTACT").expectStatus().isOk();

        // 기본으로는 참가 중인 사람만
        client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(1);

        // includeCanceled=true면 내보낸 사람도 들어가고 이유가 붙는다
        client.get()
                .uri("/api/v1/meetups/{id}/participants?includeCanceled=true", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(2)
                .jsonPath("$[?(@.status == 'REMOVED_BY_HOST')].removalReason")
                .isEqualTo(List.of("NO_CONTACT"))
                // 남은 사람에게는 이유 항목이 없다
                .jsonPath("$[?(@.status == 'JOINED')].removalReason")
                .isEqualTo(List.of());
    }

    @Test
    @DisplayName("답을 놓쳐 다시 보내면 409이고, 참가자 보기로 결과를 확인한다")
    void repeatedRemovalConflicts() {
        String hostToken = Api.signUpActive(client, "kakao-9509", "두번내보내").accessToken();
        Long meetupId = openMeetup(hostToken, 2);
        String member = Api.signUpActive(client, "kakao-9510", "두번대상").accessToken();
        Meetups.join(client, hostToken, member, meetupId);
        Long participantId = firstParticipantId(meetupId, hostToken);

        remove(participantId, hostToken, "OTHER").expectStatus().isOk();
        remove(participantId, hostToken, "OTHER")
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PARTICIPANT_NOT_JOINED");

        // 정말 내보내졌는지는 그 번호의 상태로 확인한다 (app R10 ④)
        client.get()
                .uri("/api/v1/meetups/{id}/participants?includeCanceled=true", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$[?(@.participantId == %d)].status".formatted(participantId))
                .isEqualTo(List.of("REMOVED_BY_HOST"));
    }

    @Test
    @DisplayName("본인이 먼저 취소했으면 내보낼 수 없다")
    void cannotRemoveAlreadyCanceled() {
        String hostToken = Api.signUpActive(client, "kakao-9511", "먼저취소주최").accessToken();
        Long meetupId = openMeetup(hostToken, 2);
        String member = Api.signUpActive(client, "kakao-9512", "먼저취소회원").accessToken();
        Meetups.join(client, hostToken, member, meetupId);
        Long participantId = firstParticipantId(meetupId, hostToken);

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, member))
                .exchange()
                .expectStatus()
                .isOk();

        remove(participantId, hostToken, "OTHER")
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PARTICIPANT_NOT_JOINED");
    }

    @Test
    @DisplayName("마감한 글에서는 내보낼 수 있고 취소한 글에서는 없다")
    void closedYesCanceledNo() {
        String hostToken = Api.signUpActive(client, "kakao-9513", "마감내보내").accessToken();
        Long closed = openMeetup(hostToken, 2);
        String member = Api.signUpActive(client, "kakao-9514", "마감대상").accessToken();
        Meetups.join(client, hostToken, member, closed);
        Long participantId = firstParticipantId(closed, hostToken);
        client.post()
                .uri("/api/v1/meetups/{id}/close", closed)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();
        remove(participantId, hostToken, "PLAN_CHANGED").expectStatus().isOk();

        Long canceled = openMeetup(hostToken, 2);
        String other = Api.signUpActive(client, "kakao-9515", "취소대상").accessToken();
        Meetups.join(client, hostToken, other, canceled);
        Long otherId = firstParticipantId(canceled, hostToken);
        client.post()
                .uri("/api/v1/meetups/{id}/cancel", canceled)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();
        remove(otherId, hostToken, "PLAN_CHANGED")
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_CANCELED");
    }

    @Test
    @DisplayName("시작한 모임에서는 내보낼 수 없다")
    void cannotRemoveAfterStart() {
        Api.Json host = Api.signUpActive(client, "kakao-9516", "시작내보내");
        Long meetupId = openMeetup(host.accessToken(), 2);
        String member = Api.signUpActive(client, "kakao-9517", "시작대상").accessToken();
        Meetups.join(client, host.accessToken(), member, meetupId);
        Long participantId = firstParticipantId(meetupId, host.accessToken());

        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        String token = Api.refresh(client, host.refreshToken()).accessToken();

        remove(participantId, token, "OTHER")
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_ALREADY_STARTED");
    }

    @Test
    @DisplayName("주최자가 아니면 내보낼 수 없고, 이유를 보내지 않으면 400이다")
    void onlyHostWithReason() {
        String hostToken = Api.signUpActive(client, "kakao-9518", "권한주최").accessToken();
        Long meetupId = openMeetup(hostToken, 2);
        String member = Api.signUpActive(client, "kakao-9519", "권한대상").accessToken();
        Meetups.join(client, hostToken, member, meetupId);
        Long participantId = firstParticipantId(meetupId, hostToken);

        remove(participantId, member, "OTHER")
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NOT_HOST");

        client.post()
                .uri("/api/v1/participants/{id}/remove", participantId)
                .headers(headers -> bearer(headers, hostToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("없는 참가 번호는 404다")
    void unknownParticipant() {
        String hostToken = Api.signUpActive(client, "kakao-9520", "없는번호").accessToken();
        remove(999_999L, hostToken, "OTHER")
                .expectStatus()
                .isNotFound()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PARTICIPANT_NOT_FOUND");
    }

    private Long openMeetup(String hostToken, int capacity) {
        return Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put(
                    "slots",
                    List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", capacity)));
        });
    }

    private RestTestClient.ResponseSpec remove(Long participantId, String token, String reason) {
        return client.post()
                .uri("/api/v1/participants/{id}/remove", participantId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("reason", reason))
                .exchange();
    }

    private Long firstParticipantId(Long meetupId, String hostToken) {
        return participantIdOf(meetupId, hostToken, null);
    }

    /** 닉네임으로 참가 번호를 찾는다. {@code null}이면 첫 번째. */
    private Long participantIdOf(Long meetupId, String hostToken, String nickname) {
        List<?> participants = client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(List.class)
                .returnResult()
                .getResponseBody();
        for (Object each : participants) {
            Map<?, ?> participant = (Map<?, ?>) each;
            if (nickname == null || nickname.equals(participant.get("nickname"))) {
                return Long.valueOf(String.valueOf(participant.get("participantId")));
            }
        }
        throw new IllegalStateException("참가자를 찾지 못함: " + nickname);
    }
}
