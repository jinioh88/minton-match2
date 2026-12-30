package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 모집 글 찾기와 상세 (S04~S06, T28~T35, T38, T39).
 *
 * <p>테스트가 한 데이터베이스를 함께 쓰므로 목록을 볼 때는 늘 동네로 걸러 다른 테스트의 글이 섞이지 않게 한다.
 */
@IntegrationTest
class MeetupFindTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private MeetupService meetupService;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("비회원도 상세를 볼 수 있지만 주최자는 보이지 않는다")
    void anonymousDetail() {
        String token = Api.signUpActive(client, "kakao-4001", "비회원테스트").accessToken();
        Long meetupId = Meetups.create(client, token, request -> request.put("areaCode", "11110"));

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.placeName")
                .isEqualTo("은평구민체육관")
                .jsonPath("$.composition.length()")
                .isEqualTo(1)
                .jsonPath("$.host")
                .doesNotExist()
                .jsonPath("$.forMe")
                .doesNotExist()
                .jsonPath("$.slots[0].forMe")
                .doesNotExist()
                .jsonPath("$.myEligibility.applicable")
                .isEqualTo(false)
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("NOT_LOGGED_IN");
    }

    @Test
    @DisplayName("회원에게는 주최자의 닉네임과 급수를 보여준다")
    void memberSeesHost() {
        String hostToken = Api.signUpActive(client, "kakao-4002", "주최자닉", "FEMALE", "C").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11140"));
        String guestToken = Api.signUpActive(client, "kakao-4003", "손님닉").accessToken();

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, guestToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.host.nickname")
                .isEqualTo("주최자닉")
                .jsonPath("$.host.skillLevel")
                .isEqualTo("C")
                .jsonPath("$.host.isMe")
                .isEqualTo(false)
                .jsonPath("$.forMe")
                .isEqualTo(true)
                .jsonPath("$.slots[0].forMe")
                .isEqualTo(true)
                .jsonPath("$.slots[0].myLevelInRange")
                .isEqualTo(true)
                .jsonPath("$.myEligibility.applicable")
                .isEqualTo(true)
                .jsonPath("$.myEligibility.reason")
                .doesNotExist();
    }

    @Test
    @DisplayName("프로필을 끝내지 않은 회원은 비회원처럼 보되 이유는 프로필이다")
    void profileRequiredViewer() {
        String hostToken = Api.signUpActive(client, "kakao-4004", "주최자둘").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11170"));
        String signupToken = Api.signUp(client, "kakao-4005").accessToken();

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, signupToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.host")
                .doesNotExist()
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("PROFILE_REQUIRED");
    }

    @Test
    @DisplayName("토큰이 틀리면 조용히 비회원이 되지 않고 401이다")
    void invalidTokenIsNotAnonymous() {
        String token = Api.signUpActive(client, "kakao-4006", "토큰테스트").accessToken();
        Long meetupId = Meetups.create(client, token, request -> request.put("areaCode", "11200"));

        for (String uri : List.of("/api/v1/meetups", "/api/v1/meetups/calendar", "/api/v1/meetups/" + meetupId)) {
            client.get()
                    .uri(uri)
                    .headers(headers -> headers.set(HttpHeaders.AUTHORIZATION, "Bearer eyJhbGciOiJIUzI1NiJ9.zzz.zzz"))
                    .exchange()
                    .expectStatus()
                    .isUnauthorized()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("UNAUTHORIZED");
        }
    }

    @Test
    @DisplayName("성별 조건이 맞지 않으면 내 자리가 아니라고 알려준다")
    void genderNotMatched() {
        String hostToken = Api.signUpActive(client, "kakao-4007", "여성전용주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11215");
            request.put("genderCondition", "FEMALE_ONLY");
        });
        String maleToken = Api.signUpActive(client, "kakao-4008", "남성회원", "MALE", "D").accessToken();

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, maleToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                // 급수는 맞지만 성별 조건이 맞지 않는다
                .jsonPath("$.slots[0].myLevelInRange")
                .isEqualTo(true)
                .jsonPath("$.slots[0].forMe")
                .isEqualTo(false)
                .jsonPath("$.forMe")
                .isEqualTo(false)
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("GENDER_NOT_MATCHED");
    }

    @Test
    @DisplayName("내 급수가 드는 구간이 없으면 이유를 알려준다")
    void noSlotForMyLevel() {
        String hostToken = Api.signUpActive(client, "kakao-4009", "고수모임").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11230");
            request.put("slots", List.of(Map.of("minSkillLevel", "A", "maxSkillLevel", "S", "capacity", 2)));
        });
        String token = Api.signUpActive(client, "kakao-4010", "디급회원", "MALE", "D").accessToken();

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.slots[0].myLevelInRange")
                .isEqualTo(false)
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("NO_SLOT_FOR_MY_LEVEL");
    }

    @Test
    @DisplayName("없는 모집 글은 404다")
    void notFound() {
        client.get()
                .uri("/api/v1/meetups/{id}", 99_999_999L)
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_NOT_FOUND");
    }

    @Test
    @DisplayName("지역, 날짜, 유형, 초보 환영으로 거른다")
    void filters() {
        String token = Api.signUpActive(client, "kakao-4011", "필터주최").accessToken();
        Meetups.create(client, token, request -> {
            request.put("areaCode", "11260");
            request.put("type", "PERSONAL");
        });
        Meetups.create(client, token, request -> {
            request.put("areaCode", "11260");
            request.put("type", "CLUB_GUEST");
            request.put("placeName", "중랑구민체육관");
            request.put("slots", List.of(Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 2)));
        });

        // 동네로 거르면 둘 다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11260")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(2);

        // 유형으로 거르면 하나
        client.get()
                .uri("/api/v1/meetups?areaCodes=11260&type=CLUB_GUEST")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].placeName")
                .isEqualTo("중랑구민체육관");

        // 초보 환영은 초심 자리가 남은 글만
        client.get()
                .uri("/api/v1/meetups?areaCodes=11260&beginnerWelcome=true")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].beginnerWelcome")
                .isEqualTo(true)
                .jsonPath("$.items[0].placeName")
                .isEqualTo("은평구민체육관");

        // 급수로 거르면 그 급수가 드는 구간이 있는 글만
        client.get()
                .uri("/api/v1/meetups?areaCodes=11260&skillLevels=B")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].placeName")
                .isEqualTo("중랑구민체육관");

        // 날짜 범위 밖이면 나오지 않는다 (한국 시간 기준)
        client.get()
                .uri("/api/v1/meetups?areaCodes=11260&dateFrom=2026-12-31")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(0);

        // 시작이 한국 시간 12월 30일이므로 그날까지로 거르면 나온다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11260&dateFrom=2026-12-30&dateTo=2026-12-30")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(2);
    }

    @Test
    @DisplayName("내 급수로 갈 수 있는 글이 먼저 나오고, 내 급수만으로도 거를 수 있다")
    void forMeFirst() {
        String hostToken = Api.signUpActive(client, "kakao-4012", "정렬주최").accessToken();
        // 내 급수(D)가 갈 수 없는 글이 더 이른 시각이다
        Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11290");
            request.put("startAt", "2026-12-28T05:00:00Z");
            request.put("endAt", "2026-12-28T08:00:00Z");
            request.put("slots", List.of(Map.of("minSkillLevel", "A", "maxSkillLevel", "S", "capacity", 2)));
        });
        Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11290");
            request.put("placeName", "성북구민체육관");
        });
        String token = Api.signUpActive(client, "kakao-4013", "정렬회원", "MALE", "D").accessToken();

        client.get()
                .uri("/api/v1/meetups?areaCodes=11290")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(2)
                // 시작은 더 늦지만 내 급수로 갈 수 있는 글이 먼저다
                .jsonPath("$.items[0].placeName")
                .isEqualTo("성북구민체육관")
                .jsonPath("$.items[0].forMe")
                .isEqualTo(true)
                .jsonPath("$.items[1].forMe")
                .isEqualTo(false);

        client.get()
                .uri("/api/v1/meetups?areaCodes=11290&onlyForMe=true")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].placeName")
                .isEqualTo("성북구민체육관");

        // 비회원은 내 급수만을 쓸 수 없다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11290&onlyForMe=true")
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("LOGIN_REQUIRED_FILTER");
    }

    @Test
    @DisplayName("내가 올린 글은 내 자리로 보지 않는다")
    void hostIsNotForMe() {
        String token = Api.signUpActive(client, "kakao-4014", "자기글주최").accessToken();
        Meetups.create(client, token, request -> request.put("areaCode", "11305"));

        client.get()
                .uri("/api/v1/meetups?areaCodes=11305")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items[0].forMe")
                .isEqualTo(false)
                // 카드에는 주최자를 넣지 않는다. 시안의 카드에도 주최자가 없다
                .jsonPath("$.items[0].host")
                .doesNotExist();
    }

    @Test
    @DisplayName("커서로 이어 받으면 겹치거나 빠지지 않는다")
    void cursor() {
        String token = Api.signUpActive(client, "kakao-4015", "커서주최").accessToken();
        for (int index = 0; index < 5; index++) {
            String placeName = "도봉체육관" + index;
            Meetups.create(client, token, request -> {
                request.put("areaCode", "11320");
                request.put("placeName", placeName);
            });
        }

        List<String> seen = new java.util.ArrayList<>();
        String cursor = null;
        for (int page = 0; page < 5; page++) {
            String uri = "/api/v1/meetups?areaCodes=11320&size=2" + (cursor == null ? "" : "&cursor=" + cursor);
            Map<?, ?> body = client.get()
                    .uri(uri)
                    .exchange()
                    .expectStatus()
                    .isOk()
                    .expectBody(Map.class)
                    .returnResult()
                    .getResponseBody();
            List<?> items = (List<?>) body.get("items");
            items.forEach(item -> seen.add(String.valueOf(((Map<?, ?>) item).get("placeName"))));
            cursor = (String) body.get("nextCursor");
            if (cursor == null) {
                break;
            }
        }

        assertThat(seen).hasSize(5).doesNotHaveDuplicates();
        assertThat(cursor).describedAs("다 가져오면 자리표가 없다").isNull();
    }

    @Test
    @DisplayName("로그인 상태가 바뀐 뒤 받은 자리표는 다시 불러오게 한다")
    void cursorFromAnotherViewer() {
        String token = Api.signUpActive(client, "kakao-4018", "자리표회원", "MALE", "D").accessToken();
        for (int index = 0; index < 3; index++) {
            String placeName = "서대문체육관" + index;
            Meetups.create(client, token, request -> {
                request.put("areaCode", "11500");
                request.put("placeName", placeName);
            });
        }

        // 비회원으로 받은 자리표
        String anonymousCursor = cursorOf("/api/v1/meetups?areaCodes=11500&size=1", null);
        // 회원으로 받은 자리표
        String memberCursor = cursorOf("/api/v1/meetups?areaCodes=11500&size=1", token);
        assertThat(anonymousCursor).isNotNull();
        assertThat(memberCursor).isNotNull();

        // 비회원 자리표를 회원이 쓰면 묶음이 맞지 않는다. 조용히 처음부터 읽지 않고 다시 부르게 한다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11500&size=1&cursor=" + anonymousCursor)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_CURSOR");

        // 반대 방향도 같다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11500&size=1&cursor=" + memberCursor)
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_CURSOR");

        // 깨진 자리표도 같다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11500&cursor=깨진값")
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_CURSOR");
    }

    @Test
    @DisplayName("손으로 만든 자리표의 시각이 범위를 벗어나면 500이 아니라 400이다")
    void cursorWithOutOfRangeTime() {
        // 데이터베이스의 DATETIME 범위를 넘는 값이 조회까지 내려가면 터진다
        for (String raw : List.of(
                "N|9223372036854775807|1", "N|-9223372036854775808|1", "N|253402300800000|1", "A|99999999999999999999|1")) {
            String cursor = java.util.Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            client.get()
                    .uri("/api/v1/meetups?cursor=" + cursor)
                    .exchange()
                    .expectStatus()
                    .isBadRequest()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("INVALID_CURSOR");
        }
    }

    /** 첫 쪽을 받아 자리표만 꺼낸다. 토큰이 없으면 비회원으로 부른다. */
    private String cursorOf(String uri, String token) {
        Map<?, ?> body = client.get()
                .uri(uri)
                .headers(headers -> {
                    if (token != null) {
                        bearer(headers, token);
                    }
                })
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        return (String) body.get("nextCursor");
    }

    @Test
    @DisplayName("값의 형식이 맞지 않으면 500이 아니라 400이다")
    void badParameters() {
        for (String uri : List.of(
                "/api/v1/meetups?dateFrom=2026-13-01",
                "/api/v1/meetups?dateTo=내일",
                "/api/v1/meetups?skillLevels=Z",
                "/api/v1/meetups?type=UNKNOWN",
                "/api/v1/meetups?size=없음",
                "/api/v1/meetups?beginnerWelcome=아니오",
                "/api/v1/meetups/calendar?from=2026-13-01",
                "/api/v1/meetups/abc")) {
            client.get()
                    .uri(uri)
                    .exchange()
                    .expectStatus()
                    .isBadRequest()
                    .expectBody()
                    .jsonPath("$.code")
                    .isEqualTo("INVALID_REQUEST");
        }
    }

    @Test
    @DisplayName("모임이 있는 날만 달력에 나온다")
    void calendar() {
        String token = Api.signUpActive(client, "kakao-4016", "달력주최").accessToken();
        Meetups.create(client, token, request -> request.put("areaCode", "11350"));
        Meetups.create(client, token, request -> {
            request.put("areaCode", "11350");
            request.put("placeName", "노원구민체육관");
        });
        Meetups.create(client, token, request -> {
            request.put("areaCode", "11350");
            request.put("startAt", "2027-01-05T02:00:00Z");
            request.put("endAt", "2027-01-05T05:00:00Z");
        });

        client.get()
                .uri("/api/v1/meetups/calendar?areaCodes=11350")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(2)
                .jsonPath("$[0].date")
                .isEqualTo("2026-12-30")
                .jsonPath("$[0].count")
                .isEqualTo(2)
                .jsonPath("$[1].date")
                .isEqualTo("2027-01-05")
                .jsonPath("$[1].count")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("달력 기간이 92일을 넘으면 알려준다")
    void calendarRangeTooWide() {
        client.get()
                .uri("/api/v1/meetups/calendar?from=2026-12-23&to=2027-12-23")
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("DATE_RANGE_TOO_WIDE");
    }

    @Test
    @DisplayName("시작 시각이 지나면 목록에서 빠지고 상태가 마감으로 바뀐다")
    void autoClose() {
        String token = Api.signUpActive(client, "kakao-4017", "마감주최").accessToken();
        Long meetupId = Meetups.create(client, token, request -> request.put("areaCode", "11410"));

        // 시작 시각을 넘긴다
        clock.set(Instant.parse("2026-12-30T05:00:00Z"));

        // 배치가 돌기 전에도 목록에는 보이지 않는다
        client.get()
                .uri("/api/v1/meetups?areaCodes=11410")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(0);

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("OPEN");

        assertThat(meetupService.closeStartedMeetups()).isGreaterThanOrEqualTo(1);

        client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("CLOSED")
                .jsonPath("$.myEligibility.reason")
                .isEqualTo("NOT_OPEN");
    }
}
