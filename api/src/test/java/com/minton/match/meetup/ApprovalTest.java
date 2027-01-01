package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 승인과 거절, 신청자와 참가자 보기 (S08, T45~T50, T57). */
@IntegrationTest
class ApprovalTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("주최자는 승인을 판단할 값을 한 번에 본다")
    void applicantView() {
        String hostToken = Api.signUpActive(client, "kakao-7001", "보는주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-7002", "보이는신청", "FEMALE", "D").accessToken();
        Meetups.apply(client, token, meetupId, "잘 부탁드려요");

        client.get()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(1)
                .jsonPath("$[0].nickname")
                .isEqualTo("보이는신청")
                .jsonPath("$[0].gender")
                .isEqualTo("FEMALE")
                .jsonPath("$[0].appliedSkillLevel")
                .isEqualTo("D")
                .jsonPath("$[0].currentSkillLevel")
                .isEqualTo("D")
                .jsonPath("$[0].message")
                .isEqualTo("잘 부탁드려요")
                .jsonPath("$[0].slot.label")
                .isEqualTo("D~초심")
                // 아직 끝난 모임이 없으니 모두 0이고 첫 참여다
                .jsonPath("$[0].stats.participationCount")
                .isEqualTo(0)
                .jsonPath("$[0].stats.noShowCount")
                .isEqualTo(0)
                .jsonPath("$[0].stats.playedTogetherCount")
                .isEqualTo(0)
                .jsonPath("$[0].stats.firstTime")
                .isEqualTo(true)
                .jsonPath("$[0].stats.joinedAt")
                .exists();
    }

    @Test
    @DisplayName("신청한 뒤 급수를 바꿔도 신청과 구간은 그대로다")
    void skillLevelChangedAfterApplying() {
        String hostToken = Api.signUpActive(client, "kakao-7003", "급수변경주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put(
                    "slots",
                    List.of(
                            Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 2),
                            Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 2)));
        });
        String token = Api.signUpActive(client, "kakao-7004", "급수바꾼신청", "MALE", "D").accessToken();
        Meetups.apply(client, token, meetupId);

        // 신청한 뒤 급수를 올린다
        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("skillLevel", "B"))
                .exchange()
                .expectStatus()
                .isOk();

        client.get()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                // 구간은 신청할 때의 급수로 정해진 그대로다 (D51)
                .jsonPath("$[0].slot.label")
                .isEqualTo("D~초심")
                .jsonPath("$[0].appliedSkillLevel")
                .isEqualTo("D")
                .jsonPath("$[0].currentSkillLevel")
                .isEqualTo("B")
                .jsonPath("$[0].skillLevelUpdatedAt")
                .exists();
    }

    @Test
    @DisplayName("승인하면 참가자가 되고 자리가 하나 찬다")
    void approve() {
        String hostToken = Api.signUpActive(client, "kakao-7005", "승인주최", "MALE", "C").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-7006", "승인받음", "MALE", "D").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        client.post()
                .uri("/api/v1/applications/{id}/approve", applicationId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("APPROVED");

        // 남은 자리가 줄고 급수 구성에 참가자가 들어간다 (T57, T57-2)
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.slots[0].takenCount")
                .isEqualTo(1)
                .jsonPath("$.slots[0].seatsLeft")
                .isEqualTo(3)
                // 주최자 C 한 명 + 참가자 D 한 명
                .jsonPath("$.composition.length()")
                .isEqualTo(2)
                .jsonPath("$.composition[0].skillLevel")
                .isEqualTo("C")
                .jsonPath("$.composition[1].skillLevel")
                .isEqualTo("D")
                .jsonPath("$.composition[1].count")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("참가자에게는 내 참가가, 주최자에게는 승인할 신청 수가 보인다")
    void detailAdditions() {
        String hostToken = Api.signUpActive(client, "kakao-7007", "상세주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String joined = Api.signUpActive(client, "kakao-7008", "상세참가").accessToken();
        String pending = Api.signUpActive(client, "kakao-7009", "상세대기").accessToken();
        Meetups.join(client, hostToken, joined, meetupId);
        Meetups.apply(client, pending, meetupId);

        // 참가자: 내 참가와 늦은 취소 시각
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, joined))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myParticipation.status")
                .isEqualTo("JOINED")
                .jsonPath("$.myParticipation.lateCancellationFrom")
                .isEqualTo("2026-12-29T05:00:00Z")
                .jsonPath("$.myApplication.status")
                .isEqualTo("APPROVED")
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("ALREADY_PARTICIPATING")
                .jsonPath("$.pendingApplicationCount")
                .doesNotExist();

        // 기다리는 신청자
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, pending))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myApplication.status")
                .isEqualTo("PENDING")
                .jsonPath("$.myParticipation")
                .doesNotExist()
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("ALREADY_APPLIED");

        // 주최자: 승인할 신청 수
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.pendingApplicationCount")
                .isEqualTo(1)
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("HOST");

        // 비회원에게는 아무것도 들어가지 않는다
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myApplication")
                .doesNotExist()
                .jsonPath("$.myParticipation")
                .doesNotExist()
                .jsonPath("$.pendingApplicationCount")
                .doesNotExist()
                .jsonPath("$.scheduleConflict")
                .doesNotExist();
    }

    @Test
    @DisplayName("구간 정원이 차면 더 승인할 수 없다")
    void slotFull() {
        String hostToken = Api.signUpActive(client, "kakao-7010", "정원주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1)));
        });
        String first = Api.signUpActive(client, "kakao-7011", "정원첫째").accessToken();
        String second = Api.signUpActive(client, "kakao-7012", "정원둘째").accessToken();
        Long firstApplication = Meetups.apply(client, first, meetupId);
        Long secondApplication = Meetups.apply(client, second, meetupId);

        Meetups.approve(client, hostToken, firstApplication);

        client.post()
                .uri("/api/v1/applications/{id}/approve", secondApplication)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_FULL")
                // 문구는 신청자와 주최자 양쪽에 맞아야 한다 (app R8)
                .jsonPath("$.message")
                .isEqualTo("이 구간의 자리가 모두 찼어요");

        // 자리가 찼으니 새 신청도 막힌다
        String third = Api.signUpActive(client, "kakao-7013", "정원셋째").accessToken();
        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, third))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_FULL");
    }

    @Test
    @DisplayName("신청자와 내 신청의 구간에도 실제 인원이 들어간다")
    void nestedSlotHasRealCounts() {
        String hostToken = Api.signUpActive(client, "kakao-7023", "구간인원주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 2)));
        });
        String joined = Api.signUpActive(client, "kakao-7024", "구간인원참가").accessToken();
        String waiting = Api.signUpActive(client, "kakao-7025", "구간인원대기").accessToken();
        Meetups.join(client, hostToken, joined, meetupId);
        Meetups.apply(client, waiting, meetupId);

        // 주최자가 보는 신청자의 구간 (web R8)
        client.get()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$[0].slot.capacity")
                .isEqualTo(2)
                .jsonPath("$[0].slot.takenCount")
                .isEqualTo(1)
                .jsonPath("$[0].slot.seatsLeft")
                .isEqualTo(1);

        // 참가자가 보는 내 참가의 구간
        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, joined))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.myParticipation.slot.takenCount")
                .isEqualTo(1)
                .jsonPath("$.myParticipation.slot.seatsLeft")
                .isEqualTo(1);

        // 주최자가 보는 참가자의 구간
        client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$[0].slot.takenCount")
                .isEqualTo(1)
                .jsonPath("$[0].slot.seatsLeft")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("이미 처리한 신청은 다시 처리할 수 없다")
    void alreadyDecided() {
        String hostToken = Api.signUpActive(client, "kakao-7014", "두번처리주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-7015", "두번처리").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);
        Meetups.approve(client, hostToken, applicationId);

        for (String action : List.of("approve", "reject")) {
            client.post()
                    .uri("/api/v1/applications/{id}/" + action, applicationId)
                    .headers(headers -> bearer(headers, hostToken))
                    .exchange()
                    .expectStatus()
                    .isEqualTo(409)
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("APPLICATION_NOT_PENDING");
        }
    }

    @Test
    @DisplayName("주최자가 아니면 신청자를 보거나 처리할 수 없다")
    void notHost() {
        String hostToken = Api.signUpActive(client, "kakao-7016", "남의글주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-7017", "남의글신청").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);
        String other = Api.signUpActive(client, "kakao-7018", "남남").accessToken();

        client.get()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, other))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NOT_HOST");

        client.post()
                .uri("/api/v1/applications/{id}/approve", applicationId)
                .headers(headers -> bearer(headers, other))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NOT_HOST");

        client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, other))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NOT_HOST");
    }

    @Test
    @DisplayName("주최자는 참가자를 본다")
    void participants() {
        String hostToken = Api.signUpActive(client, "kakao-7019", "참가자주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-7020", "참가자하나", "MALE", "D").accessToken();
        Meetups.join(client, hostToken, token, meetupId);

        client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(1)
                .jsonPath("$[0].nickname")
                .isEqualTo("참가자하나")
                .jsonPath("$[0].skillLevel")
                .isEqualTo("D")
                .jsonPath("$[0].status")
                .isEqualTo("JOINED")
                .jsonPath("$[0].lateCancellation")
                .isEqualTo(false);
    }

    @Test
    @DisplayName("같은 시간에 가기로 한 모임이 있으면 알려준다")
    void scheduleConflict() {
        String hostToken = Api.signUpActive(client, "kakao-7021", "겹침주최").accessToken();
        Long joinedMeetup = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        Long otherMeetup = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "겹치는체육관");
        });
        String token = Api.signUpActive(client, "kakao-7022", "겹침회원").accessToken();
        Meetups.join(client, hostToken, token, joinedMeetup);

        // 같은 시간의 다른 글을 열면 이미 가기로 한 모임을 알려준다
        client.get()
                .uri("/api/v1/meetups/{id}", otherMeetup)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.scheduleConflict.kind")
                .isEqualTo("GOING")
                .jsonPath("$.scheduleConflict.meetupId")
                .isEqualTo(joinedMeetup);

        // 참가 중인 글 자신을 열면 자기 자신은 세지 않는다
        client.get()
                .uri("/api/v1/meetups/{id}", joinedMeetup)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.scheduleConflict.kind")
                .isEqualTo("NONE")
                .jsonPath("$.scheduleConflict.meetupId")
                .doesNotExist();
    }
}
