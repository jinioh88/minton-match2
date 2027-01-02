package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.meetup.Meetups;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.notification.service.NotificationDispatcher;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.RecordingPushSender;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 모임에서 생긴 일이 알림으로 남는지 (S13, T75·T76).
 *
 * <p>승인이나 수정 같은 요청이 <b>저장만 하고 끝나는지</b>, 받을 사람과 문구가 맞는지, 보내지 않기로 한 것
 * (N12)이 정말 가지 않는지 본다. 보내는 것은 발송기가 따로 하므로 여기서는 {@code dispatchOne}으로 확인한다.
 *
 * <p>동네는 관악구로 모은다.
 */
@IntegrationTest
@Import(RecordingPushSender.class)
class MeetupNotificationTest {

    private static final String AREA = "11620";

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private RecordingPushSender.Recorder pushSender;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationDispatcher dispatcher;

    @BeforeEach
    void resetSender() {
        pushSender.reset();
    }

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("신청하면 주최자에게, 승인하면 신청자에게 알림이 남는다")
    void applicationAndApproval() {
        Api.Json host = Api.signUpActive(client, "kakao-9861", "알림주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json applicant = Api.signUpActive(client, "kakao-9862", "알림신청");

        Long applicationId = Meetups.apply(client, applicant.accessToken(), meetupId);

        Notification received = only(host.memberId(), NotificationType.APPLICATION_RECEIVED);
        assertThat(received.title()).isEqualTo("새 신청이 왔어요");
        assertThat(received.body())
                .describedAs("본문은 늘 `일시 · 동네`다 (G8)")
                .isEqualTo("수 12/30 14:00 · 관악구");
        assertThat(received.applicationId()).isEqualTo(applicationId);

        Meetups.approve(client, host.accessToken(), applicationId);

        Notification approved = only(applicant.memberId(), NotificationType.APPLICATION_APPROVED);
        assertThat(approved.title()).isEqualTo("신청이 승인됐어요");
    }

    @Test
    @DisplayName("거절하면 신청자에게 알림이 남는다")
    void rejection() {
        Api.Json host = Api.signUpActive(client, "kakao-9863", "거절알림주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json applicant = Api.signUpActive(client, "kakao-9864", "거절알림신청");
        Long applicationId = Meetups.apply(client, applicant.accessToken(), meetupId);

        client.post()
                .uri("/api/v1/applications/{id}/reject", applicationId)
                .headers(headers -> bearer(headers, host.accessToken()))
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(only(applicant.memberId(), NotificationType.APPLICATION_REJECTED).title())
                .isEqualTo("이번에는 함께하지 못해요");
    }

    @Test
    @DisplayName("승인 전 신청 취소는 주최자에게 알리지 않고, 참가 취소는 알린다")
    void cancellation() {
        Api.Json host = Api.signUpActive(client, "kakao-9865", "취소알림주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json first = Api.signUpActive(client, "kakao-9866", "승인전취소");
        Meetups.apply(client, first.accessToken(), meetupId);

        client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, first.accessToken()))
                .exchange()
                .expectStatus()
                .isNoContent();

        assertThat(notificationsOf(host.memberId(), NotificationType.PARTICIPANT_CANCELED))
                .describedAs("승인 전 취소는 알리지 않는다 (N12)")
                .isEmpty();

        // 승인 뒤의 참가 취소는 알린다 (S10의 남은 완료 조건)
        Api.Json second = Api.signUpActive(client, "kakao-9867", "참가후취소");
        Meetups.join(client, host.accessToken(), second.accessToken(), meetupId);
        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, second.accessToken()))
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(only(host.memberId(), NotificationType.PARTICIPANT_CANCELED).title())
                .isEqualTo("참가자가 취소했어요");
    }

    @Test
    @DisplayName("내보내면 내보내진 사람에게 알림이 남고, 이유는 넣지 않는다")
    void removal() {
        Api.Json host = Api.signUpActive(client, "kakao-9868", "내보내알림주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json member = Api.signUpActive(client, "kakao-9869", "내보내알림대상");
        Meetups.join(client, host.accessToken(), member.accessToken(), meetupId);
        Long participantId = firstParticipantId(meetupId, host.accessToken());

        client.post()
                .uri("/api/v1/participants/{id}/remove", participantId)
                .headers(headers -> bearer(headers, host.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("reason", "SKILL_MISMATCH"))
                .exchange()
                .expectStatus()
                .isOk();

        Notification removed = only(member.memberId(), NotificationType.PARTICIPANT_REMOVED);
        assertThat(removed.title()).isEqualTo("주최자가 참가를 취소했어요");
        assertThat(removed.body())
                .describedAs("고른 이유는 푸시에 넣지 않는다 — 잠금 화면에 보인다 (G8)")
                .doesNotContain("급수");
    }

    @Test
    @DisplayName("일시나 장소를 바꾸면 신청자와 참가자에게 알림이 남는다")
    void updated() {
        Api.Json host = Api.signUpActive(client, "kakao-9870", "수정알림주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json waiting = Api.signUpActive(client, "kakao-9871", "수정알림신청");
        Api.Json joined = Api.signUpActive(client, "kakao-9872", "수정알림참가");
        Meetups.apply(client, waiting.accessToken(), meetupId);
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        update(meetupId, host.accessToken(), body -> {
            body.put("version", 0);
            body.put("startAt", "2026-12-30T06:00:00Z");
            body.put("endAt", "2026-12-30T09:00:00Z");
        });

        assertThat(only(waiting.memberId(), NotificationType.MEETUP_UPDATED).title())
                .isEqualTo("모임 일시가 바뀌었어요");
        assertThat(only(joined.memberId(), NotificationType.MEETUP_UPDATED).title())
                .isEqualTo("모임 일시가 바뀌었어요");

        // 참가비만 바꾸면 알리지 않는다 (B4)
        update(meetupId, host.accessToken(), body -> {
            body.put("version", 1);
            body.put("feeWon", 9000);
        });
        assertThat(notificationsOf(waiting.memberId(), NotificationType.MEETUP_UPDATED))
                .describedAs("참가비는 화면에서만 보여준다")
                .hasSize(1);

        // 장소를 바꾸면 판이 달라 다시 간다
        update(meetupId, host.accessToken(), body -> {
            body.put("version", 2);
            body.put("placeName", "관악구민체육관");
        });
        assertThat(notificationsOf(waiting.memberId(), NotificationType.MEETUP_UPDATED))
                .hasSize(2);
        assertThat(notificationsOf(waiting.memberId(), NotificationType.MEETUP_UPDATED).getLast().title())
                .isEqualTo("모임 장소가 바뀌었어요");
    }

    @Test
    @DisplayName("글을 취소하면 신청자와 참가자에게 알림이 남는다")
    void canceled() {
        Api.Json host = Api.signUpActive(client, "kakao-9873", "글취소알림주최");
        Long meetupId = meetup(host.accessToken());
        Api.Json waiting = Api.signUpActive(client, "kakao-9874", "글취소알림신청");
        Api.Json joined = Api.signUpActive(client, "kakao-9875", "글취소알림참가");
        Meetups.apply(client, waiting.accessToken(), meetupId);
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);

        client.post()
                .uri("/api/v1/meetups/{id}/cancel", meetupId)
                .headers(headers -> bearer(headers, host.accessToken()))
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(only(waiting.memberId(), NotificationType.MEETUP_CANCELED).title())
                .isEqualTo("모임이 취소됐어요");
        assertThat(only(joined.memberId(), NotificationType.MEETUP_CANCELED).title())
                .isEqualTo("모임이 취소됐어요");
        assertThat(notificationsOf(host.memberId(), NotificationType.MEETUP_CANCELED))
                .describedAs("자기가 취소한 주최자에게는 보내지 않는다")
                .isEmpty();
    }

    @Test
    @DisplayName("저장된 알림이 기기로 나가고, 앱이 받는 값이 들어 있다")
    void sendsToDevice() {
        Api.Json host = Api.signUpActive(client, "kakao-9876", "발송확인주최");
        client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, host.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", "fid-9876", "platform", "ANDROID"))
                .exchange()
                .expectStatus()
                .isCreated();
        Long meetupId = meetup(host.accessToken());
        String applicant = Api.signUpActive(client, "kakao-9877", "발송확인신청").accessToken();
        Meetups.apply(client, applicant, meetupId);

        Notification notification = only(host.memberId(), NotificationType.APPLICATION_RECEIVED);
        dispatcher.dispatchOne(notification.id());

        RecordingPushSender.Recorder.Sent sent = pushSender.sent().getLast();
        assertThat(sent.installationId()).isEqualTo("fid-9876");
        assertThat(sent.message().title()).isEqualTo("새 신청이 왔어요");
        assertThat(sent.message().data())
                .containsEntry("type", "APPLICATION_RECEIVED")
                .containsEntry("screen", "MEETUP_MANAGE")
                .containsEntry("meetupId", String.valueOf(meetupId))
                .containsEntry("memberId", String.valueOf(host.memberId()));
    }

    private Long meetup(String hostToken) {
        return Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "관악체육관" + System.nanoTime() % 100000);
        });
    }

    private void update(Long meetupId, String token, Consumer<Map<String, Object>> customizer) {
        Map<String, Object> body = new HashMap<>();
        customizer.accept(body);
        client.patch()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus()
                .isOk();
    }

    private List<Notification> notificationsOf(Long memberId, NotificationType type) {
        return notificationRepository.findAll().stream()
                .filter(each -> each.memberId().equals(memberId))
                .filter(each -> each.type() == type)
                .sorted(java.util.Comparator.comparing(Notification::id))
                .toList();
    }

    private Notification only(Long memberId, NotificationType type) {
        List<Notification> found = notificationsOf(memberId, type);
        assertThat(found).describedAs("%s 알림이 하나여야 한다", type).hasSize(1);
        return found.getFirst();
    }

    private Long firstParticipantId(Long meetupId, String hostToken) {
        List<?> participants = client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(List.class)
                .returnResult()
                .getResponseBody();
        return Long.valueOf(String.valueOf(((Map<?, ?>) participants.getFirst()).get("participantId")));
    }
}
