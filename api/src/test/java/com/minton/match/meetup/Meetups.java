package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 모집 글 테스트에서 쓰는 도우미.
 *
 * <p>기준 요청은 고정 시계(2026-12-23T00:00:00Z, 한국 시간 12월 23일 오전 9시)에 맞춰 둔다. 시작은 12월 30일 오후 2시다.
 */
public final class Meetups {

    public static final String START_AT = "2026-12-30T05:00:00Z";
    static final String END_AT = "2026-12-30T08:00:00Z";

    private Meetups() {}

    /** 기준 요청에 바꿀 값을 덮어쓴다. */
    static Map<String, Object> request(Consumer<Map<String, Object>> customizer) {
        Map<String, Object> body = new HashMap<>();
        body.put("type", "PERSONAL");
        body.put("startAt", START_AT);
        body.put("endAt", END_AT);
        body.put("areaCode", "11380");
        body.put("placeName", "은평구민체육관");
        body.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 4)));
        customizer.accept(body);
        return body;
    }

    static Long create(RestTestClient client, String token) {
        return create(client, token, request -> {});
    }

    /** 신청한다. 돌려주는 것은 신청 번호다. */
    static Long apply(RestTestClient client, String token, Long meetupId, String message) {
        Map<?, ?> applied = client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(message == null ? Map.of() : Map.of("message", message))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        return Long.valueOf(String.valueOf(applied.get("applicationId")));
    }

    public static Long apply(RestTestClient client, String token, Long meetupId) {
        return apply(client, token, meetupId, null);
    }

    /** 승인한다. */
    public static void approve(RestTestClient client, String hostToken, Long applicationId) {
        client.post()
                .uri("/api/v1/applications/{id}/approve", applicationId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();
    }

    /** 신청하고 바로 승인까지 한다. 참가자를 만들 때 쓴다. */
    public static void join(RestTestClient client, String hostToken, String memberToken, Long meetupId) {
        approve(client, hostToken, apply(client, memberToken, meetupId));
    }

    /** 모집 글을 올리고 번호를 돌려준다. */
    public static Long create(RestTestClient client, String token, Consumer<Map<String, Object>> customizer) {
        Map<?, ?> created = client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(request(customizer))
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        return Long.valueOf(String.valueOf(created.get("meetupId")));
    }
}
