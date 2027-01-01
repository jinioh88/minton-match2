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

/** 신청과 승인 전 취소 (S07, T40~T44). */
@IntegrationTest
class ApplicationTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("한마디를 적어 신청하면 승인을 기다린다")
    void apply() {
        String hostToken = Api.signUpActive(client, "kakao-6001", "신청주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6002", "신청회원", "MALE", "D").accessToken();

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", "  처음 가는데 잘 부탁드려요  "))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody()
                .jsonPath("$.applicationId")
                .exists()
                .jsonPath("$.status")
                .isEqualTo("PENDING")
                // 구간은 서버가 내 급수로 정한다 (D36)
                .jsonPath("$.slot.label")
                .isEqualTo("D~초심")
                .jsonPath("$.message")
                .isEqualTo("처음 가는데 잘 부탁드려요")
                .jsonPath("$.decidedAt")
                .doesNotExist();
    }

    @Test
    @DisplayName("한마디 없이도 신청할 수 있다")
    void applyWithoutMessage() {
        String hostToken = Api.signUpActive(client, "kakao-6003", "한마디없음주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6004", "한마디없음").accessToken();

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody()
                .jsonPath("$.message")
                .doesNotExist();
    }

    @Test
    @DisplayName("내 급수가 드는 구간이 없으면 신청할 수 없다")
    void noSlotForMyLevel() {
        String hostToken = Api.signUpActive(client, "kakao-6005", "고수만주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("slots", List.of(Map.of("minSkillLevel", "A", "maxSkillLevel", "S", "capacity", 2)));
        });
        String token = Api.signUpActive(client, "kakao-6006", "디급신청", "MALE", "D").accessToken();

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NO_SLOT_FOR_MY_LEVEL");
    }

    @Test
    @DisplayName("성별 조건이 맞지 않으면 신청할 수 없다")
    void genderNotMatched() {
        String hostToken = Api.signUpActive(client, "kakao-6007", "여성전용").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("genderCondition", "FEMALE_ONLY");
        });
        String token = Api.signUpActive(client, "kakao-6008", "남성신청", "MALE", "D").accessToken();

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("GENDER_NOT_MATCHED");
    }

    @Test
    @DisplayName("내가 올린 모임에는 신청할 수 없다")
    void hostCannotApply() {
        String hostToken = Api.signUpActive(client, "kakao-6009", "자기신청").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("HOST_CANNOT_APPLY");
    }

    @Test
    @DisplayName("같은 글에 두 번 신청할 수 없다")
    void cannotApplyTwice() {
        String hostToken = Api.signUpActive(client, "kakao-6010", "중복신청주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6011", "중복신청").accessToken();
        Meetups.apply(client, token, meetupId);

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("ALREADY_APPLIED");
    }

    @Test
    @DisplayName("승인 전에 취소하고 다시 신청할 수 있다")
    void cancelAndApplyAgain() {
        String hostToken = Api.signUpActive(client, "kakao-6012", "취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6013", "취소신청").accessToken();
        Meetups.apply(client, token, meetupId);

        client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isNoContent();

        // 다시 신청할 수 있다 (D38)
        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isCreated();
    }

    @Test
    @DisplayName("기다리는 신청이 없으면 취소할 수 없다")
    void cancelWithoutApplication() {
        String hostToken = Api.signUpActive(client, "kakao-6014", "없는신청주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6015", "없는신청").accessToken();

        client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("APPLICATION_NOT_FOUND");
    }

    @Test
    @DisplayName("승인된 뒤에는 신청 취소가 아니라 참가 취소를 해야 한다")
    void cancelAfterApproved() {
        String hostToken = Api.signUpActive(client, "kakao-6016", "승인후취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6017", "승인후취소").accessToken();
        Meetups.join(client, hostToken, token, meetupId);

        client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("ALREADY_APPROVED");
    }

    @Test
    @DisplayName("거절당한 글에는 다시 신청할 수 없다")
    void rejectedCannotApplyAgain() {
        String hostToken = Api.signUpActive(client, "kakao-6018", "거절주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-6019", "거절당함").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        client.post()
                .uri("/api/v1/applications/{id}/reject", applicationId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("REJECTED");

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("APPLICATION_REJECTED");
    }

    @Test
    @DisplayName("토큰이 없으면 신청할 수 없다")
    void requiresToken() {
        String hostToken = Api.signUpActive(client, "kakao-6020", "토큰없는신청").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));

        client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }
}
