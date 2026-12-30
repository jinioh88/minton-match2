package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

import com.minton.match.meetup.service.MeetupPolicy;
import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 모집 글 올리기 (S03, T22~T27). */
@IntegrationTest
class MeetupCreateTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("급수 구간별 인원을 정해 모집 글을 올린다")
    void create() {
        String token = Api.signUpActive(client, "kakao-3001", "글올리기셔틀").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {
                    request.put("feeWon", 8000);
                    request.put("description", "  초보도 환영합니다  ");
                    request.put("matchTypes", List.of("MIXED_DOUBLES", "MENS_DOUBLES"));
                    request.put("genderCondition", "ANY");
                    request.put(
                            "slots",
                            List.of(
                                    Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 1),
                                    Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 2)));
                    request.put("reservedMembers", List.of(Map.of("skillLevel", "B", "count", 1)));
                }))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody()
                .jsonPath("$.meetupId")
                .exists()
                .jsonPath("$.status")
                .isEqualTo("OPEN")
                .jsonPath("$.area.name")
                .isEqualTo("은평구")
                .jsonPath("$.placeName")
                .isEqualTo("은평구민체육관")
                .jsonPath("$.feeWon")
                .isEqualTo(8000)
                .jsonPath("$.description")
                .isEqualTo("초보도 환영합니다")
                .jsonPath("$.matchTypes")
                .isEqualTo(List.of("MENS_DOUBLES", "MIXED_DOUBLES"))
                // 시안처럼 높은 급수 구간을 먼저 보여준다
                .jsonPath("$.slots[0].label")
                .isEqualTo("B~C")
                .jsonPath("$.slots[0].seatsLeft")
                .isEqualTo(1)
                .jsonPath("$.slots[1].label")
                .isEqualTo("D~초심")
                .jsonPath("$.slots[1].seatsLeft")
                .isEqualTo(2)
                .jsonPath("$.slots[1].takenCount")
                .isEqualTo(0)
                // 주최자(D)와 확보한 인원(B 1명)이 급수 구성에 들어간다. 급수가 높은 쪽부터다
                .jsonPath("$.composition[0].skillLevel")
                .isEqualTo("B")
                .jsonPath("$.composition[0].count")
                .isEqualTo(1)
                .jsonPath("$.composition[1].skillLevel")
                .isEqualTo("D")
                .jsonPath("$.composition[1].count")
                .isEqualTo(1)
                .jsonPath("$.beginnerWelcome")
                .isEqualTo(true)
                .jsonPath("$.beginnerSeatsLeft")
                .isEqualTo(2)
                // 내가 올린 글이므로 신청할 수 없다
                .jsonPath("$.myEligibility.applicable")
                .isEqualTo(false)
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("HOST")
                .jsonPath("$.host.nickname")
                .isEqualTo("글올리기셔틀")
                .jsonPath("$.host.isMe")
                .isEqualTo(true);
    }

    @Test
    @DisplayName("확보한 인원은 남은 자리를 줄이지 않는다")
    void reservedMembersDoNotTakeSeats() {
        String token = Api.signUpActive(client, "kakao-3002", "라켓").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> request.put(
                        "reservedMembers",
                        List.of(Map.of("skillLevel", "C", "count", 3), Map.of("skillLevel", "A", "count", 2)))))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody()
                .jsonPath("$.slots[0].capacity")
                .isEqualTo(4)
                .jsonPath("$.slots[0].seatsLeft")
                .isEqualTo(4)
                // 구간 밖 급수(A)도 구성에 들어간다
                .jsonPath("$.composition.length()")
                .isEqualTo(3);
    }

    @Test
    @DisplayName("급수 구간이 서로 겹치면 올릴 수 없다")
    void overlappingSlots() {
        String token = Api.signUpActive(client, "kakao-3003", "깃털").accessToken();

        List<List<Map<String, Object>>> overlapping = List.of(
                List.of(
                        Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 2),
                        Map.of("minSkillLevel", "D", "maxSkillLevel", "C", "capacity", 2)),
                List.of(
                        Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "A", "capacity", 2),
                        Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 2)),
                List.of(
                        Map.of("minSkillLevel", "C", "maxSkillLevel", "C", "capacity", 2),
                        Map.of("minSkillLevel", "C", "maxSkillLevel", "C", "capacity", 2)));

        for (List<Map<String, Object>> slots : overlapping) {
            client.post()
                    .uri("/api/v1/meetups")
                    .headers(headers -> bearer(headers, token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Meetups.request(request -> request.put("slots", slots)))
                    .exchange()
                    .expectStatus()
                    .isBadRequest()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("SLOT_RANGE_OVERLAPPED");
        }
    }

    @Test
    @DisplayName("구간의 급수 순서가 뒤집히면 올릴 수 없다")
    void invalidSlotRange() {
        String token = Api.signUpActive(client, "kakao-3004", "스매시").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> request.put(
                        "slots", List.of(Map.of("minSkillLevel", "B", "maxSkillLevel", "D", "capacity", 2)))))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_RANGE_INVALID");
    }

    @Test
    @DisplayName("시각은 30분 단위로만 고를 수 있다")
    void timeUnit() {
        String token = Api.signUpActive(client, "kakao-3005", "클리어").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> request.put("startAt", "2026-12-30T05:15:00Z")))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_TIME_UNIT_INVALID");
    }

    @Test
    @DisplayName("종료가 시작보다 이르거나 12시간을 넘으면 올릴 수 없다")
    void duration() {
        String token = Api.signUpActive(client, "kakao-3006", "드라이브").accessToken();

        for (String endAt : List.of("2026-12-30T04:00:00Z", "2026-12-30T18:00:00Z")) {
            client.post()
                    .uri("/api/v1/meetups")
                    .headers(headers -> bearer(headers, token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Meetups.request(request -> request.put("endAt", endAt)))
                    .exchange()
                    .expectStatus()
                    .isBadRequest()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("MEETUP_DURATION_INVALID");
        }
    }

    @Test
    @DisplayName("오늘부터 60일 뒤까지만 올릴 수 있다")
    void dateRange() {
        String token = Api.signUpActive(client, "kakao-3007", "헤어핀").accessToken();

        // 61일 뒤 (한국 시간 기준 오늘은 2026-12-23이므로 2027-02-21까지)
        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {
                    request.put("startAt", "2027-02-22T05:00:00Z");
                    request.put("endAt", "2027-02-22T08:00:00Z");
                }))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_DATE_OUT_OF_RANGE");

        // 지난 시각
        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {
                    request.put("startAt", "2026-12-22T05:00:00Z");
                    request.put("endAt", "2026-12-22T08:00:00Z");
                }))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_DATE_OUT_OF_RANGE");
    }

    @Test
    @DisplayName("고를 수 없는 동네면 올릴 수 없다")
    void unknownArea() {
        String token = Api.signUpActive(client, "kakao-3008", "푸시").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> request.put("areaCode", "41111")))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("AREA_NOT_FOUND");
    }

    @Test
    @DisplayName("한도를 벗어난 값은 항목별로 알려준다")
    void limits() {
        String token = Api.signUpActive(client, "kakao-3009", "네트").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {
                    request.put("placeName", "체");
                    request.put("feeWon", 200000);
                    request.put(
                            "slots", List.of(Map.of("minSkillLevel", "D", "maxSkillLevel", "C", "capacity", 30)));
                }))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST")
                .jsonPath("$.fields.length()")
                .isEqualTo(3);
    }

    @Test
    @DisplayName("같은 시각, 같은 장소에 또 올리면 먼저 올라간 글을 알려준다")
    void duplicated() {
        String token = Api.signUpActive(client, "kakao-3010", "리시브").accessToken();
        Long first = Meetups.create(client, token);

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {}))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_DUPLICATED")
                .jsonPath("$.meetupId")
                .isEqualTo(first);
    }

    @Test
    @DisplayName("장소 이름 끝에 공백이 있어도 같은 글로 본다")
    void duplicatedIgnoringSurroundingSpaces() {
        String token = Api.signUpActive(client, "kakao-3014", "공백주최").accessToken();
        Long first = Meetups.create(client, token, request -> request.put("placeName", "공백체육관 "));

        // 휴대전화 자동 완성이 끝에 공백을 붙이는 일이 잦다. 다듬기 전의 값으로 찾으면 중복 막기가 뚫린다
        for (String placeName : List.of("공백체육관 ", " 공백체육관", "공백체육관")) {
            client.post()
                    .uri("/api/v1/meetups")
                    .headers(headers -> bearer(headers, token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Meetups.request(request -> request.put("placeName", placeName)))
                    .exchange()
                    .expectStatus()
                    .isEqualTo(409)
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("MEETUP_DUPLICATED")
                    .jsonPath("$.meetupId")
                    .isEqualTo(first);
        }
    }

    @Test
    @DisplayName("장소 이름이 공백뿐이면 올릴 수 없다")
    void blankPlaceName() {
        String token = Api.signUpActive(client, "kakao-3015", "공백이름").accessToken();

        for (String placeName : List.of("   ", " 가 ", "")) {
            client.post()
                    .uri("/api/v1/meetups")
                    .headers(headers -> bearer(headers, token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Meetups.request(request -> request.put("placeName", placeName)))
                    .exchange()
                    .expectStatus()
                    .isBadRequest()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("INVALID_REQUEST");
        }
    }

    @Test
    @DisplayName("장소 이름과 설명의 앞뒤 공백은 저장하지 않는다")
    void stripsPlaceNameAndDescription() {
        String token = Api.signUpActive(client, "kakao-3016", "다듬기").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {
                    request.put("placeName", "  다듬기체육관  ");
                    request.put("description", "   ");
                }))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody()
                .jsonPath("$.placeName")
                .isEqualTo("다듬기체육관")
                // 공백만 적은 설명은 적지 않은 것으로 본다
                .jsonPath("$.description")
                .doesNotExist();
    }

    @Test
    @DisplayName("목록 안에 빈 값이 들어와도 500이 아니라 400이다")
    void nullInsideLists() {
        String token = Api.signUpActive(client, "kakao-3017", "빈값목록").accessToken();

        List<java.util.function.Consumer<Map<String, Object>>> cases = List.of(
                request -> {
                    List<Object> slots = new java.util.ArrayList<>();
                    slots.add(null);
                    request.put("slots", slots);
                },
                request -> {
                    List<Object> reserved = new java.util.ArrayList<>();
                    reserved.add(null);
                    request.put("reservedMembers", reserved);
                },
                request -> {
                    List<Object> matchTypes = new java.util.ArrayList<>();
                    matchTypes.add(null);
                    request.put("matchTypes", matchTypes);
                });

        for (java.util.function.Consumer<Map<String, Object>> each : cases) {
            client.post()
                    .uri("/api/v1/meetups")
                    .headers(headers -> bearer(headers, token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Meetups.request(each))
                    .exchange()
                    .expectStatus()
                    .isBadRequest()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("INVALID_REQUEST");
        }
    }

    @Test
    @DisplayName("시각이나 장소가 다르면 또 올릴 수 있다")
    void notDuplicatedWhenDifferent() {
        String token = Api.signUpActive(client, "kakao-3011", "서브").accessToken();
        Meetups.create(client, token);

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> request.put("placeName", "불광체육관")))
                .exchange()
                .expectStatus()
                .isCreated();
    }

    @Test
    @DisplayName("모집 중인 글이 10개면 더 올릴 수 없다")
    void openLimit() {
        String token = Api.signUpActive(client, "kakao-3012", "로브").accessToken();
        for (int index = 0; index < 10; index++) {
            String placeName = "체육관" + index;
            Meetups.create(client, token, request -> request.put("placeName", placeName));
        }

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> request.put("placeName", "열한번째체육관")))
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_LIMIT_EXCEEDED")
                // 앱은 이 문구를 그대로 보여준다. 몇 개까지인지 알 수 있어야 한다
                .jsonPath("$.message")
                .isEqualTo("모집 중인 글은 " + MeetupPolicy.MAX_OPEN_MEETUPS + "개까지 올릴 수 있어요")
                .jsonPath("$.meetupId")
                .doesNotExist();
    }

    @Test
    @DisplayName("토큰이 없으면 올릴 수 없다")
    void requiresToken() {
        client.post()
                .uri("/api/v1/meetups")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {}))
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    @DisplayName("프로필을 끝내지 않은 회원은 올릴 수 없다")
    void requiresProfile() {
        String token = Api.signUp(client, "kakao-3013").accessToken();

        client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(request -> {}))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PROFILE_REQUIRED");
    }
}
