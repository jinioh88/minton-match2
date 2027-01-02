package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.meetup.Meetups;
import com.minton.match.meetup.service.MeetupReminderService;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 모임 전 안내 (N6, D59, T77).
 *
 * <p>고정 시계는 2026-12-23T00:00:00Z(한국 시간 12/23 09:00)이고 기준 모임은 12/30 오후 2시에 시작한다.
 * 그러면 안내 시각은 <b>12/29 저녁 8시(UTC 11:00)</b>다.
 *
 * <p>동네는 서초구로 모은다.
 */
@IntegrationTest
class MeetupReminderTest {

    private static final String AREA = "11650";

    /** 기준 모임(12/30 14:00 시작)의 안내 시각 — 12/29 20:00 한국 시간. */
    private static final Instant REMIND_AT = Instant.parse("2026-12-29T11:00:00Z");

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private MeetupReminderService reminderService;

    @Autowired
    private NotificationRepository notificationRepository;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("전날 저녁 8시에 주최자와 참가자에게 한 번 간다")
    void remindsHostAndParticipants() {
        Api.Json host = Api.signUpActive(client, "kakao-9881", "안내주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json joined = Api.signUpActive(client, "kakao-9882", "안내참가");
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        // 8시 1분 전에는 가지 않는다. 돌아온 수는 같은 클래스의 다른 모임까지 세므로 **이 모임**만 본다
        clock.set(REMIND_AT.minusSeconds(60));
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), meetupId)).isEmpty();

        clock.set(REMIND_AT);
        reminderService.remindUpcoming();

        Notification toHost = only(host.memberId(), meetupId);
        assertThat(toHost.title()).isEqualTo("내일 모임이 있어요");
        assertThat(toHost.screen().name())
                .describedAs("주최자는 모임 관리를 연다")
                .isEqualTo("MEETUP_MANAGE");
        assertThat(only(joined.memberId(), meetupId).screen().name())
                .describedAs("참가자는 상세를 연다")
                .isEqualTo("MEETUP_DETAIL");

        // 1분마다 돌아도 한 번만 간다
        clock.set(REMIND_AT.plusSeconds(60));
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), meetupId)).hasSize(1);
    }

    @Test
    @DisplayName("참가자가 없는 모임은 보내지 않는다")
    void noParticipantsNoReminder() {
        Api.Json host = Api.signUpActive(client, "kakao-9883", "참가자없는안내");
        Long meetupId = meetup(host.accessToken());
        // 기다리는 신청만 있고 참가자는 없다
        String applicant = Api.signUpActive(client, "kakao-9884", "안내신청만").accessToken();
        Meetups.apply(client, applicant, meetupId);

        clock.set(REMIND_AT);
        reminderService.remindUpcoming();

        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("혼자 올려 둔 글에 알림이 갈 이유가 없다 (N6)")
                .isEmpty();
    }

    @Test
    @DisplayName("안내 시각이 지난 뒤에 올라온 모임에는 보내지 않는다")
    void noReminderForLateCreatedMeetup() {
        // 안내 시각(12/29 20:00)이 지난 12/29 22:00에 글을 올린다
        clock.set(Instant.parse("2026-12-29T13:00:00Z"));
        Api.Json host = Api.signUpActive(client, "kakao-9885", "늦게올린안내");
        Long meetupId = meetup(host.accessToken());
        Api.Json joined = Api.signUpActive(client, "kakao-9886", "늦게올린참가");
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        reminderService.remindUpcoming();

        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("방금 승인 알림을 받은 사람에게 몇 분 뒤 또 보내는 꼴이다 (D59)")
                .isEmpty();
    }

    @Test
    @DisplayName("취소된 모임과 이미 시작한 모임에는 보내지 않는다")
    void noReminderForCanceledOrStarted() {
        Api.Json host = Api.signUpActive(client, "kakao-9887", "취소안내주최");
        Long canceled = meetup(host.accessToken());
        Api.Json joined = Api.signUpActive(client, "kakao-9888", "취소안내참가");
        Meetups.join(client, host.accessToken(), joined.accessToken(), canceled);
        client.post()
                .uri("/api/v1/meetups/{id}/cancel", canceled)
                .headers(headers -> bearer(headers, host.accessToken()))
                .exchange()
                .expectStatus()
                .isOk();

        clock.set(REMIND_AT);
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), canceled)).isEmpty();

        // 이미 시작한 모임도 후보에서 빠진다
        clock.set(Instant.parse("2026-12-30T06:00:00Z"));
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), canceled)).isEmpty();
    }

    @Test
    @DisplayName("안내한 뒤 다른 날로 옮기면 새 날짜의 전날에 다시 간다")
    void remindsAgainAfterDateChange() {
        Api.Json host = Api.signUpActive(client, "kakao-9889", "날짜이동안내");
        Long meetupId = meetup(host.accessToken());
        Api.Json joined = Api.signUpActive(client, "kakao-9890", "날짜이동참가");
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        clock.set(REMIND_AT);
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), meetupId)).hasSize(1);

        // 12/31로 옮긴다. 수정은 시작 전까지 할 수 있다.
        // 시계를 옮겼으므로 접근 토큰이 만료됐다 — 갱신 토큰으로 새로 받는다
        String token = Api.refresh(client, host.refreshToken()).accessToken();
        Map<String, Object> body = new HashMap<>();
        body.put("version", 0);
        body.put("startAt", "2026-12-31T05:00:00Z");
        body.put("endAt", "2026-12-31T08:00:00Z");
        client.patch()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus()
                .isOk();

        // 새 날짜의 전날(12/30) 저녁 8시에 다시 간다
        clock.set(Instant.parse("2026-12-30T11:00:00Z"));
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("중복 방지 값에 시작 날짜가 들어가 새 날짜에는 다시 간다")
                .hasSize(2);
    }

    @Test
    @DisplayName("모임 당일에는 보내지 않는다")
    void noReminderOnTheDay() {
        Api.Json host = Api.signUpActive(client, "kakao-9891", "당일안내주최");
        Long meetupId = meetup(host.accessToken());

        // 당일 오전 10시(한국 시간)에 첫 참가자를 승인한다. 시작은 오후 2시다
        clock.set(Instant.parse("2026-12-30T01:00:00Z"));
        String token = Api.refresh(client, host.refreshToken()).accessToken();
        Api.Json joined = Api.signUpActive(client, "kakao-9892", "당일안내참가");
        Meetups.join(client, token, joined.accessToken(), meetupId);

        reminderService.remindUpcoming();

        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("당일에 `내일 모임이 있어요`는 거짓말이다")
                .isEmpty();
        assertThat(remindersOf(joined.memberId(), meetupId)).isEmpty();
    }

    @Test
    @DisplayName("저녁 8시 뒤에 승인된 사람에게는 보내지 않는다")
    void noReminderForLateJoiner() {
        Api.Json host = Api.signUpActive(client, "kakao-9893", "늦은승인주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json early = Api.signUpActive(client, "kakao-9894", "8시전참가");
        Meetups.join(client, host.accessToken(), early.accessToken(), meetupId);

        // 전날 밤 11시에 한 명 더 승인한다
        clock.set(Instant.parse("2026-12-29T14:00:00Z"));
        String token = Api.refresh(client, host.refreshToken()).accessToken();
        Api.Json late = Api.signUpActive(client, "kakao-9895", "8시후참가");
        Meetups.join(client, token, late.accessToken(), meetupId);

        reminderService.remindUpcoming();

        assertThat(remindersOf(early.memberId(), meetupId))
                .describedAs("8시까지 확정된 사람에게는 간다")
                .hasSize(1);
        assertThat(remindersOf(late.memberId(), meetupId))
                .describedAs("승인 알림을 받고 몇 분 뒤 또 보내지 않는다")
                .isEmpty();
    }

    @Test
    @DisplayName("8시 뒤에 들어온 사람만 있으면 주최자에게도 보내지 않는다")
    void noReminderWhenOnlyLateJoiners() {
        Api.Json host = Api.signUpActive(client, "kakao-9896", "늦은참가만주최");
        Long meetupId = meetup(host.accessToken());

        clock.set(Instant.parse("2026-12-29T14:00:00Z"));
        String token = Api.refresh(client, host.refreshToken()).accessToken();
        Api.Json late = Api.signUpActive(client, "kakao-9897", "늦은참가만참가");
        Meetups.join(client, token, late.accessToken(), meetupId);

        reminderService.remindUpcoming();

        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("8시까지 확정된 참가자가 없으면 주최자에게도 보내지 않는다 (N6)")
                .isEmpty();
        assertThat(remindersOf(late.memberId(), meetupId)).isEmpty();
    }

    @Test
    @DisplayName("일시를 당일로 옮기면 안내가 가지 않는다")
    void noReminderAfterMovingToToday() {
        Api.Json host = Api.signUpActive(client, "kakao-9898", "당일이동주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "서초이동체육관");
            request.put("startAt", "2027-01-04T05:00:00Z");
            request.put("endAt", "2027-01-04T08:00:00Z");
        });
        Api.Json joined = Api.signUpActive(client, "kakao-9899", "당일이동참가");
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        // 12/30 오전 10시에 그날 저녁 6시로 옮긴다
        clock.set(Instant.parse("2026-12-30T01:00:00Z"));
        String token = Api.refresh(client, host.refreshToken()).accessToken();
        Map<String, Object> body = new HashMap<>();
        body.put("version", 0);
        body.put("startAt", "2026-12-30T09:00:00Z");
        body.put("endAt", "2026-12-30T12:00:00Z");
        client.patch()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus()
                .isOk();

        reminderService.remindUpcoming();

        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("변경 알림에 이어 `내일 모임이 있어요`가 또 가면 안 된다")
                .isEmpty();
    }

    @Test
    @DisplayName("전날 밤에 꺼졌다가 자정 전에 켜지면 늦게라도 보내고, 당일에 켜지면 보내지 않는다")
    void catchesUpBeforeMidnightOnly() {
        Api.Json host = Api.signUpActive(client, "kakao-9900", "서버꺼짐주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json joined = Api.signUpActive(client, "kakao-9931", "서버꺼짐참가");
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        // 전날 밤 11시 30분에 켜졌다. 8시를 놓쳤지만 아직 그날이다
        clock.set(Instant.parse("2026-12-29T14:30:00Z"));
        reminderService.remindUpcoming();
        assertThat(remindersOf(host.memberId(), meetupId))
                .describedAs("그날 안이면 늦게라도 보낸다")
                .hasSize(1);

        // 다른 모임은 당일에 켜졌다 — 그때는 보내지 않는다
        Api.Json other = Api.signUpActive(client, "kakao-9932", "당일켜짐주최");
        clock.set(FixedClockConfiguration.FIXED_NOW);
        Long otherId = meetup(other.accessToken());
        Api.Json otherJoined = Api.signUpActive(client, "kakao-9933", "당일켜짐참가");
        Meetups.join(client, other.accessToken(), otherJoined.accessToken(), otherId);

        clock.set(Instant.parse("2026-12-30T00:30:00Z")); // 한국 시간 12/30 09:30
        reminderService.remindUpcoming();
        assertThat(remindersOf(other.memberId(), otherId))
                .describedAs("그날을 넘기면 보내지 않는다")
                .isEmpty();
    }

    private Long meetup(String hostToken) {
        return Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "서초체육관" + System.nanoTime() % 100000);
        });
    }

    private List<Notification> remindersOf(Long memberId, Long meetupId) {
        return notificationRepository.findAll().stream()
                .filter(each -> each.memberId().equals(memberId))
                .filter(each -> each.meetupId().equals(meetupId))
                .filter(each -> each.type() == NotificationType.MEETUP_REMINDER)
                .toList();
    }

    private Notification only(Long memberId, Long meetupId) {
        List<Notification> found = remindersOf(memberId, meetupId);
        assertThat(found).hasSize(1);
        return found.getFirst();
    }
}
