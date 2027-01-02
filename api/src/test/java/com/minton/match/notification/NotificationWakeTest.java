package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.member.domain.Member;
import com.minton.match.member.repository.MemberRepository;
import com.minton.match.notification.domain.NotificationScreen;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.service.NotificationWriter;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.RecordingPushSender;
import java.time.Duration;
import java.util.Map;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 알림을 저장하면 <b>커밋된 뒤에 발송기가 깨어나는지</b> (S13).
 *
 * <p>나머지 테스트는 이 깨우기를 꺼 둔다 — 딴 스레드로 돌아서 시각을 고정해 둔 확인이 그때그때 달라진다.
 * 여기서만 켜고, <b>깨어나서 실제로 나가는지만</b> 본다.
 *
 * <p>정기 실행(10초)은 여기서도 꺼져 있다. 그러니 알림이 나갔다면 커밋 뒤 깨우기로 나간 것이다.
 */
@IntegrationTest
@Import(RecordingPushSender.class)
@TestPropertySource(properties = "app.notification.wake-on-commit=true")
class NotificationWakeTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private RecordingPushSender.Recorder pushSender;

    @Autowired
    private NotificationWriter writer;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("알림을 저장하면 커밋된 뒤에 저절로 나간다")
    void wakesAfterCommit() {
        pushSender.reset();
        Api.Json member = Api.signUpActive(client, "kakao-9851", "깨우기");
        client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, member.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", "fid-9851", "platform", "ANDROID"))
                .exchange()
                .expectStatus()
                .isCreated();

        transactionTemplate.executeWithoutResult(status -> {
            Member receiver = memberRepository.findById(member.memberId()).orElseThrow();
            writer.write(
                    receiver,
                    NotificationType.APPLICATION_APPROVED,
                    NotificationScreen.MEETUP_DETAIL,
                    "신청이 승인됐어요",
                    "토 1/16 14:00 · 은평구",
                    1L,
                    null,
                    null,
                    "wake-9851",
                    clock.instant(),
                    clock.instant());
        });

        // 아무도 발송기를 직접 부르지 않았다. 깨우기로 나가야 한다
        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(pushSender.countTo("fid-9851")).isEqualTo(1));
    }
}
