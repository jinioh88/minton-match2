package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.member.domain.Member;
import com.minton.match.member.repository.MemberRepository;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationScreen;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.NotificationDeliveryRepository;
import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.notification.service.NotificationCleanupService;
import com.minton.match.notification.service.NotificationDispatcher;
import com.minton.match.notification.service.NotificationWriter;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.RecordingPushSender;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;

/** 알림 기록 지우기 (N14, T88). */
@IntegrationTest
@Import(RecordingPushSender.class)
class NotificationCleanupTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private NotificationWriter writer;

    @Autowired
    private NotificationDispatcher dispatcher;

    @Autowired
    private NotificationCleanupService cleanupService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationDeliveryRepository deliveryRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("30일이 지난 기록은 지워지고 그 전의 것은 남는다")
    void deletesAfterThirtyDays() {
        Long memberId = memberWithDevice("kakao-9961", "기록삭제", "fid-9961");
        Notification old = write(memberId, "cleanup-old");
        dispatcher.dispatchOne(old.id());
        assertThat(deliveryRepository.findDeviceIds(old.id()))
                .describedAs("보낸 기록도 함께 남아야 지워지는 것을 볼 수 있다")
                .isNotEmpty();

        // 29일 뒤에는 남는다
        clock.set(FixedClockConfiguration.FIXED_NOW.plus(java.time.Duration.ofDays(29)));
        cleanupService.deleteOld();
        assertThat(notificationRepository.findById(old.id())).isPresent();

        // 31일 뒤에는 지워진다
        clock.set(FixedClockConfiguration.FIXED_NOW.plus(java.time.Duration.ofDays(31)));
        cleanupService.deleteOld();

        assertThat(notificationRepository.findById(old.id())).isEmpty();
        assertThat(deliveryRepository.findDeviceIds(old.id()))
                .describedAs("가리키는 곳이 없는 보낸 기록이 남으면 안 된다")
                .isEmpty();
    }

    @Test
    @DisplayName("지워진 뒤에는 같은 중복 방지 값으로 다시 저장된다")
    void dedupeKeyIsFreedAfterDeletion() {
        Long memberId = memberWithDevice("kakao-9962", "값풀림", "fid-9962");
        write(memberId, "cleanup-reuse");
        assertThat(write(memberId, "cleanup-reuse")).describedAs("아직은 막힌다").isNull();

        clock.set(FixedClockConfiguration.FIXED_NOW.plus(java.time.Duration.ofDays(31)));
        cleanupService.deleteOld();

        assertThat(write(memberId, "cleanup-reuse"))
                .describedAs("기록이 지워졌으면 같은 값을 다시 쓸 수 있다")
                .isNotNull();
    }

    @Test
    @DisplayName("탈퇴하면 그 회원의 기록을 바로 지운다")
    void deletesAllOfMember() {
        Long memberId = memberWithDevice("kakao-9963", "탈퇴삭제", "fid-9963");
        Notification first = write(memberId, "cleanup-member-1");
        Notification second = write(memberId, "cleanup-member-2");
        dispatcher.dispatchOne(first.id());

        int deleted = cleanupService.deleteAllOf(memberId);

        assertThat(deleted).isEqualTo(2);
        assertThat(notificationRepository.findById(first.id())).isEmpty();
        assertThat(notificationRepository.findById(second.id())).isEmpty();
        assertThat(deliveryRepository.findDeviceIds(first.id())).isEmpty();
    }

    private Notification write(Long memberId, String dedupeKey) {
        return transactionTemplate.execute(status -> {
            Member member = memberRepository.findById(memberId).orElseThrow();
            return writer.write(
                            member,
                            NotificationType.APPLICATION_APPROVED,
                            NotificationScreen.MEETUP_DETAIL,
                            "신청이 승인됐어요",
                            "토 1/16 14:00 · 은평구",
                            1L,
                            null,
                            null,
                            dedupeKey,
                            clock.instant(),
                            clock.instant())
                    .orElse(null);
        });
    }

    private Long memberWithDevice(String providerUserId, String nickname, String installationId) {
        Api.Json member = Api.signUpActive(client, providerUserId, nickname);
        client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, member.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", installationId, "platform", "ANDROID"))
                .exchange()
                .expectStatus()
                .isCreated();
        return member.memberId();
    }
}
