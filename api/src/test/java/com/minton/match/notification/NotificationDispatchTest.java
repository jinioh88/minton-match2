package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.meetup.Meetups;
import com.minton.match.member.domain.Member;
import com.minton.match.member.repository.MemberRepository;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationScreen;
import com.minton.match.notification.domain.NotificationStatus;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.DeviceRepository;
import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.notification.service.NotificationDispatcher;
import com.minton.match.notification.service.NotificationWriter;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.RecordingPushSender;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 알림을 저장하고 보내는 방식 (S13, T73·T74).
 *
 * <p><b>Firebase 없이 확인하는 것을 모았다.</b> 같은 알림이 두 번 가지 않는지, 기기 하나만 실패했을 때의
 * 재시도, 멈춘 행의 회수, 끊긴 설치 ID를 지우는 것, 조용한 시간과 하루 한도.
 *
 * <p>빈자리 알림은 <b>진짜 모집 글을 만들어</b> 건다. 보낼 때 자리가 남아 있는지 보기 때문에(N7) 없는 글
 * 번호로는 나가지 않는다.
 */
@IntegrationTest
@Import(RecordingPushSender.class)
class NotificationDispatchTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private RecordingPushSender.Recorder pushSender;

    @Autowired
    private NotificationWriter writer;

    @Autowired
    private NotificationDispatcher dispatcher;

    @Autowired
    private com.minton.match.notification.service.NotificationStore store;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void resetSender() {
        pushSender.reset();
    }

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("정기 발송(dispatchDue)으로도 알림이 나간다")
    void dispatchDueSends() {
        Long memberId = memberWithDevice("kakao-9815", "정기발송", "fid-9815");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9815").orElseThrow();

        // **밖에서 dispatchOne 을 직접 부르지 않는다.** 실제 서버가 쓰는 길로 보낸다 —
        // 같은 객체 안에서 부르면 프록시를 타지 않아 트랜잭션이 걸리지 않는다 (2027-01-02)
        // 같은 클래스의 다른 테스트가 남긴 알림까지 집으므로 개수가 아니라 **이 알림**을 본다
        int handled = dispatcher.dispatchDue();

        assertThat(handled).isGreaterThanOrEqualTo(1);
        assertThat(pushSender.countTo("fid-9815")).isEqualTo(1);
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.SENT);
        assertThat(attemptsOf(notification.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("알림 하나가 터져도 뒤의 알림은 나간다")
    void oneFailureDoesNotBlockTheRest() {
        Long first = memberWithDevice("kakao-9816", "터지는알림", "fid-9816");
        Long second = memberWithDevice("kakao-9817", "뒤의알림", "fid-9817");
        pushSender.markThrowing("fid-9816");

        write(first, NotificationType.APPLICATION_APPROVED, "k-9816").orElseThrow();
        Notification later =
                write(second, NotificationType.APPLICATION_APPROVED, "k-9817").orElseThrow();

        dispatcher.dispatchDue();

        assertThat(pushSender.countTo("fid-9817"))
                .describedAs("앞의 하나가 터져도 뒤는 가야 한다")
                .isEqualTo(1);
        assertThat(statusOf(later.id())).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    @DisplayName("보내는 사이 기기가 지워져도 간 기록과 시도 횟수가 남는다")
    void deviceRemovedWhileSending() {
        Long memberId = memberWithDevice("kakao-9818", "보내는중삭제", "fid-9818-a");
        registerDevice(memberId, "fid-9818-b");
        pushSender.markUnregistered("fid-9818-a");
        // 보내는 사이에 로그아웃으로 그 기기가 사라진 상황을 꾸민다
        pushSender.onSend(() -> transactionTemplate.executeWithoutResult(
                status -> deviceRepository.deleteByInstallationId("fid-9818-a")));

        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9818").orElseThrow();
        dispatcher.dispatchOne(notification.id());

        assertThat(pushSender.countTo("fid-9818-b")).isEqualTo(1);
        assertThat(statusOf(notification.id()))
                .describedAs("한 대라도 갔으면 보냄이다. 통째로 되돌려지면 안 된다")
                .isEqualTo(NotificationStatus.SENT);
        assertThat(attemptsOf(notification.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("보내는 동안 상태가 보내는 중이다")
    void statusIsSendingWhileSending() {
        Long memberId = memberWithDevice("kakao-9819", "보내는중상태", "fid-9819");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9819").orElseThrow();

        // 보내는 동안 다른 트랜잭션에서 상태를 본다. 한 트랜잭션에 묶여 있으면 아직 PENDING이다
        pushSender.onSend(() -> transactionTemplate.executeWithoutResult(status -> assertThat(
                        notificationRepository.findById(notification.id()).orElseThrow().status())
                .describedAs("집기와 보내기가 한 트랜잭션이면 밖에서는 PENDING으로 보인다")
                .isEqualTo(NotificationStatus.SENDING)));

        dispatcher.dispatchOne(notification.id());

        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    @DisplayName("기기가 모두 끊겼으면 보냄이 아니라 기기 없음이다")
    void allUnregisteredIsNoDevice() {
        Long memberId = memberWithDevice("kakao-9820", "모두끊김", "fid-9820");
        pushSender.markUnregistered("fid-9820");

        Notification notification = writeSeatAlert(memberId, 7L, "k-9820");
        dispatcher.dispatchOne(notification.id());

        assertThat(statusOf(notification.id()))
                .describedAs("아무도 받지 못했다. 빈자리 알림이면 하루 한도에도 잘못 세어진다")
                .isEqualTo(NotificationStatus.NO_DEVICE);
        assertThat(deviceRepository.findByInstallationId("fid-9820")).isEmpty();
    }

    @Test
    @DisplayName("밤에 미룬 것은 시도 횟수에 들어가지 않는다")
    void postponeDoesNotCountAsAttempt() {
        Long memberId = memberWithDevice("kakao-9821", "미룸횟수", "fid-9821");
        clock.set(Instant.parse("2026-12-23T14:00:00Z")); // 한국 시간 23:00
        Notification notification = writeSeatAlert(memberId, 8L, "k-9821");

        dispatcher.dispatchOne(notification.id());

        assertThat(attemptsOf(notification.id()))
                .describedAs("미루면 아직 보내 본 것이 아니다")
                .isEqualTo(0);
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    @DisplayName("발송이 느려도 요청이 느려지지 않고 연결을 하나만 쓴다")
    void slowSendingDoesNotSlowRequests() {
        Long memberId = memberWithDevice("kakao-9841", "느린발송", "fid-9841");
        // 발송기를 3초 멈춰 둔다
        pushSender.delay(3000);
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9841").orElseThrow();

        // 발송을 딴 스레드로 돌려 두고, 그동안 보통 요청이 바로 되는지 본다
        Thread sending = new Thread(() -> dispatcher.dispatchOne(notification.id()));
        sending.start();
        try {
            long startedAt = System.currentTimeMillis();
            // 발송이 트랜잭션과 연결을 쥐고 있으면 이 조회가 함께 느려지거나 막힌다
            client.get()
                    .uri("/api/v1/areas")
                    .exchange()
                    .expectStatus()
                    .isOk();
            long took = System.currentTimeMillis() - startedAt;
            assertThat(took)
                    .describedAs("FCM을 기다리는 동안 DB 연결과 행 잠금을 쥐고 있으면 안 된다")
                    .isLessThan(2000);
        } finally {
            try {
                sending.join(20_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    @DisplayName("집는 단계에서 터져 시도 횟수가 0이어도 실패가 적힌다")
    void recordsFailureWithoutAttempt() {
        Long memberId = memberWithDevice("kakao-9822", "영회실패", "fid-9822");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9822").orElseThrow();

        // 집는 단계에서 터지면 시도 횟수가 0인 채로 실패를 적게 된다.
        // 그대로 두면 차례를 계산할 수 없어 횟수 제한 없이 10초마다 다시 한다
        store.recordFailure(notification.id(), "집다 터짐", clock.instant());

        assertThat(attemptsOf(notification.id()))
                .describedAs("한 번은 세어야 차례가 줄어든다")
                .isEqualTo(1);
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.PENDING);
        assertThat(sendAfterOf(notification.id()))
                .describedAs("첫 차례인 1분 뒤로 밀린다")
                .isEqualTo(clock.instant().plusSeconds(60));
    }

    @Test
    @DisplayName("같은 중복 방지 값으로 두 번 저장하면 하나만 남는다")
    void dedupeKeyBlocksSecondWrite() {
        Long memberId = memberWithDevice("kakao-9801", "중복방지", "fid-9801");
        String key = "APPLICATION_APPROVED:" + memberId + ":1";

        Optional<Notification> first = write(memberId, NotificationType.APPLICATION_APPROVED, key);
        Optional<Notification> second = write(memberId, NotificationType.APPLICATION_APPROVED, key);

        assertThat(first).isPresent();
        assertThat(second).describedAs("두 번째는 저장되지 않는다").isEmpty();
        assertThat(notificationRepository.findByDedupeKey(key)).isPresent();
    }

    @Test
    @DisplayName("중복 방지 값이 비어 있으면 여럿 저장된다")
    void nullDedupeKeyAllowsMany() {
        Long memberId = memberWithDevice("kakao-9802", "값없음", "fid-9802");

        // 보내지 않기로 한 알림은 값을 비우므로, 비운 것끼리는 서로를 막으면 안 된다
        assertThat(write(memberId, NotificationType.SEAT_AVAILABLE, null)).isPresent();
        assertThat(write(memberId, NotificationType.SEAT_AVAILABLE, null)).isPresent();
    }

    @Test
    @DisplayName("발송기를 동시에 여럿 돌려도 한 번만 보낸다")
    void concurrentDispatchSendsOnce() throws Exception {
        Long memberId = memberWithDevice("kakao-9803", "동시발송", "fid-9803");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9803").orElseThrow();

        List<Boolean> claimed = inParallel(8, () -> dispatcher.dispatchOne(notification.id()));

        assertThat(claimed.stream().filter(Boolean::booleanValue).count())
                .describedAs("하나만 집어야 한다")
                .isEqualTo(1);
        assertThat(pushSender.countTo("fid-9803")).isEqualTo(1);
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    @DisplayName("기기 둘 중 하나만 실패하면 다시 보낼 때 성공한 기기에는 가지 않는다")
    void retryOnlyGoesToFailedDevice() {
        Long memberId = memberWithDevice("kakao-9804", "한쪽실패", "fid-9804-a");
        registerDevice(memberId, "fid-9804-b");
        pushSender.markFailing("fid-9804-b");

        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9804").orElseThrow();
        dispatcher.dispatchOne(notification.id());

        // 한쪽은 갔고 한쪽은 실패했다. **일부만 갔으면 `보냄`이 아니다** —
        // 그러면 실패한 기기가 끝내 받지 못한다
        assertThat(pushSender.countTo("fid-9804-a")).isEqualTo(1);
        assertThat(pushSender.countTo("fid-9804-b")).isEqualTo(0);
        assertThat(statusOf(notification.id()))
                .describedAs("한 대라도 실패하면 다시 해 볼 차례로 남는다")
                .isEqualTo(NotificationStatus.PENDING);

        // 고쳐진 뒤 다시 보내면 **실패했던 기기에만** 간다
        pushSender.clearFailing("fid-9804-b");
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(120));
        dispatcher.dispatchOne(notification.id());

        assertThat(pushSender.countTo("fid-9804-a"))
                .describedAs("이미 보낸 기기에 두 번 가면 안 된다")
                .isEqualTo(1);
        assertThat(pushSender.countTo("fid-9804-b")).isEqualTo(1);
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    @DisplayName("보내는 중에 멈춘 행은 5분 뒤 회수되고, 보낸 기기는 건너뛴다")
    void reclaimsStaleAndSkipsDeliveredDevices() {
        Long memberId = memberWithDevice("kakao-9806", "멈춘행", "fid-9806-a");
        registerDevice(memberId, "fid-9806-b");
        pushSender.markFailing("fid-9806-b");

        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9806").orElseThrow();
        dispatcher.dispatchOne(notification.id());
        assertThat(pushSender.countTo("fid-9806-a")).isEqualTo(1);

        // FCM에 보낸 뒤 기록하기 전에 서버가 꺼진 상황을 꾸민다 — `보내는 중`으로 두고 멈춘다.
        // 첫 시도가 실패해 1분 뒤로 밀려 있으므로, 그 뒤의 시각으로 집는다
        Instant claimedAt = FixedClockConfiguration.FIXED_NOW.plusSeconds(120);
        transactionTemplate.executeWithoutResult(
                status -> notificationRepository.claim(notification.id(), claimedAt, claimedAt.minusSeconds(1)));
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.SENDING);

        // 5분이 지나기 전에는 회수되지 않는다
        clock.set(claimedAt.plusSeconds(60));
        assertThat(dispatcher.dispatchOne(notification.id()))
                .describedAs("5분 전에는 집히지 않는다")
                .isFalse();

        // 5분이 지나면 회수되고, 이미 보낸 기기에는 다시 가지 않는다
        pushSender.clearFailing("fid-9806-b");
        clock.set(claimedAt.plusSeconds(6 * 60));
        assertThat(dispatcher.dispatchOne(notification.id())).isTrue();
        assertThat(pushSender.countTo("fid-9806-a"))
                .describedAs("이미 보낸 기기에 두 번 가면 안 된다")
                .isEqualTo(1);
        assertThat(pushSender.countTo("fid-9806-b")).isEqualTo(1);
    }

    @Test
    @DisplayName("끊긴 설치 ID는 기기를 지우고, 그냥 실패한 것은 지우지 않는다")
    void deletesOnlyUnregistered() {
        Long memberId = memberWithDevice("kakao-9807", "끊긴기기", "fid-9807-a");
        registerDevice(memberId, "fid-9807-b");
        pushSender.markUnregistered("fid-9807-a");
        pushSender.markFailing("fid-9807-b");

        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9807").orElseThrow();
        dispatcher.dispatchOne(notification.id());

        assertThat(deviceRepository.findByInstallationId("fid-9807-a"))
                .describedAs("UNREGISTERED는 기기를 지운다")
                .isEmpty();
        assertThat(deviceRepository.findByInstallationId("fid-9807-b"))
                .describedAs("그냥 실패한 것은 지우지 않는다. 내용이 잘못돼도 같은 오류가 나기 때문이다")
                .isPresent();
    }

    @Test
    @DisplayName("받을 기기가 없으면 기기 없음으로 남는다")
    void noDevice() {
        Long memberId = memberOnly("kakao-9808", "기기없음");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9808").orElseThrow();

        dispatcher.dispatchOne(notification.id());

        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.NO_DEVICE);
        assertThat(pushSender.sent()).isEmpty();
    }

    @Test
    @DisplayName("세 번까지 다시 해 보고 그래도 안 되면 실패로 둔다")
    void givesUpAfterThreeRetries() {
        Long memberId = memberWithDevice("kakao-9809", "세번실패", "fid-9809");
        pushSender.markFailing("fid-9809");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9809").orElseThrow();

        // 1분, 5분, 30분 뒤로 밀린다
        dispatcher.dispatchOne(notification.id());
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.PENDING);
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(2 * 60));
        dispatcher.dispatchOne(notification.id());
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.PENDING);
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(10 * 60));
        dispatcher.dispatchOne(notification.id());
        assertThat(statusOf(notification.id())).isEqualTo(NotificationStatus.PENDING);

        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(60 * 60));
        dispatcher.dispatchOne(notification.id());
        assertThat(statusOf(notification.id()))
                .describedAs("네 번째는 더 하지 않는다")
                .isEqualTo(NotificationStatus.FAILED);
    }

    @Test
    @DisplayName("빈자리 알림은 밤에 보내지 않고 다음 아침 8시로 미룬다")
    void postponesSeatAlertAtNight() {
        Long memberId = memberWithDevice("kakao-9810", "밤알림", "fid-9810");
        Long meetupId = openMeetup(hostToken("kakao-9823", "밤알림주최"));
        // 한국 시간 2026-12-23 23:00 (UTC 14:00)
        clock.set(Instant.parse("2026-12-23T14:00:00Z"));
        Notification notification = writeSeatAlert(memberId, meetupId, "k-9810");

        dispatcher.dispatchOne(notification.id());

        assertThat(pushSender.sent()).describedAs("밤에는 보내지 않는다").isEmpty();
        assertThat(sendAfterOf(notification.id()))
                .describedAs("`그날 아침 8시`가 아니라 `다음에 오는 아침 8시`다")
                .isEqualTo(Instant.parse("2026-12-23T23:00:00Z")); // 한국 시간 12/24 08:00

        // 아침이 되면 나간다
        clock.set(Instant.parse("2026-12-23T23:00:00Z"));
        dispatcher.dispatchOne(notification.id());
        assertThat(pushSender.countTo("fid-9810")).isEqualTo(1);
    }

    @Test
    @DisplayName("빈자리 말고 다른 알림은 밤에도 바로 보낸다")
    void sendsOtherTypesAtNight() {
        Long memberId = memberWithDevice("kakao-9811", "밤승인", "fid-9811");
        clock.set(Instant.parse("2026-12-23T14:00:00Z"));
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9811").orElseThrow();

        dispatcher.dispatchOne(notification.id());

        assertThat(pushSender.countTo("fid-9811")).isEqualTo(1);
    }

    @Test
    @DisplayName("빈자리 알림은 같은 글에 하루 한 번, 한 사람에게 하루 다섯 건까지다")
    void seatAlertDailyCaps() {
        Long memberId = memberWithDevice("kakao-9812", "하루한도", "fid-9812");
        String host = hostToken("kakao-9824", "하루한도주최");
        List<Long> meetupIds = new java.util.ArrayList<>();
        for (int index = 0; index < 6; index++) {
            meetupIds.add(openMeetup(host));
        }

        // 같은 글에 두 번째는 보내지 않는다 (N13)
        Notification first = writeSeatAlert(memberId, meetupIds.getFirst(), "k-9812-a");
        dispatcher.dispatchOne(first.id());
        Notification again = writeSeatAlert(memberId, meetupIds.getFirst(), "k-9812-b");
        dispatcher.dispatchOne(again.id());
        assertThat(statusOf(again.id())).isEqualTo(NotificationStatus.SKIPPED);
        assertThat(dedupeKeyOf(again.id()))
                .describedAs("보내지 않은 알림은 중복 방지 값을 비워 다음 알림을 막지 않는다")
                .isNull();

        // 다른 글로 넉 건 더 보내면 다섯 건이 된다
        for (int index = 1; index <= 4; index++) {
            Notification each = writeSeatAlert(memberId, meetupIds.get(index), "k-9812-" + index);
            dispatcher.dispatchOne(each.id());
            assertThat(statusOf(each.id())).isEqualTo(NotificationStatus.SENT);
        }

        // 여섯 번째는 보내지 않는다 (N8)
        Notification sixth = writeSeatAlert(memberId, meetupIds.getLast(), "k-9812-6");
        dispatcher.dispatchOne(sixth.id());
        assertThat(statusOf(sixth.id())).isEqualTo(NotificationStatus.SKIPPED);
        assertThat(pushSender.countTo("fid-9812")).isEqualTo(5);
    }

    @Test
    @DisplayName("앱이 받는 값에 종류, 화면, 글 번호, 받는 회원이 들어간다")
    void pushDataCarriesWhatAppNeeds() {
        Long memberId = memberWithDevice("kakao-9813", "받는값", "fid-9813");
        Notification notification =
                write(memberId, NotificationType.APPLICATION_APPROVED, "k-9813").orElseThrow();

        dispatcher.dispatchOne(notification.id());

        RecordingPushSender.Recorder.Sent sent = pushSender.sent().getFirst();
        assertThat(sent.message().data())
                .containsEntry("type", "APPLICATION_APPROVED")
                .containsEntry("screen", "MEETUP_DETAIL")
                .containsEntry("memberId", String.valueOf(memberId));
        assertThat(sent.message().channelId())
                .describedAs("빈자리 말고는 `모임 소식` 채널이다")
                .isEqualTo("meetup_news");

        Long other = memberWithDevice("kakao-9814", "빈자리채널", "fid-9814");
        Notification seat = writeSeatAlert(other, openMeetup(hostToken("kakao-9825", "채널주최")), "k-9814");
        dispatcher.dispatchOne(seat.id());
        assertThat(pushSender.sent().getLast().message().channelId()).isEqualTo("seat_alert");
    }

    private Optional<Notification> write(Long memberId, NotificationType type, String dedupeKey) {
        return transactionTemplate.execute(status -> {
            Member member = memberRepository.findById(memberId).orElseThrow();
            return writer.write(
                    member,
                    type,
                    NotificationScreen.MEETUP_DETAIL,
                    "제목",
                    "토 1/16 14:00 · 은평구",
                    1L,
                    null,
                    null,
                    dedupeKey,
                    clock.instant(),
                    clock.instant());
        });
    }

    private Notification writeSeatAlert(Long memberId, Long meetupId, String dedupeKey) {
        return transactionTemplate.execute(status -> {
            Member member = memberRepository.findById(memberId).orElseThrow();
            return writer.write(
                            member,
                            NotificationType.SEAT_AVAILABLE,
                            NotificationScreen.MEETUP_DETAIL,
                            "갈 수 있는 모임에 자리가 있어요",
                            "토 1/16 14:00 · 은평구",
                            meetupId,
                            null,
                            null,
                            dedupeKey,
                            clock.instant(),
                            clock.instant())
                    .orElseThrow();
        });
    }

    private int attemptsOf(Long id) {
        return notificationRepository.findById(id).orElseThrow().attempts();
    }

    private NotificationStatus statusOf(Long id) {
        return notificationRepository.findById(id).orElseThrow().status();
    }

    private Instant sendAfterOf(Long id) {
        return notificationRepository.findById(id).orElseThrow().sendAfter();
    }

    private String dedupeKeyOf(Long id) {
        return notificationRepository.findById(id).orElseThrow().dedupeKey();
    }

    /** 주최자를 만든다. 빈자리 알림은 내가 올린 글에는 가지 않으므로 받는 사람과 달라야 한다. */
    private String hostToken(String providerUserId, String nickname) {
        return Api.signUpActive(client, providerUserId, nickname).accessToken();
    }

    /**
     * 자리가 남아 있는 모집 글을 만든다.
     *
     * <p>동네를 {@code 11680}으로 둔다 — {@link Api#signUpActive}가 넣는 선호 동네와 같아야 받을 사람이 된다.
     */
    private Long openMeetup(String hostToken) {
        return Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11680");
            request.put("placeName", "강남체육관" + System.nanoTime() % 1000000);
        });
    }

    private Long memberOnly(String providerUserId, String nickname) {
        Api.Json member = Api.signUpActive(client, providerUserId, nickname);
        return member.memberId();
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

    private void registerDevice(Long memberId, String installationId) {
        transactionTemplate.executeWithoutResult(status -> {
            Member member = memberRepository.findById(memberId).orElseThrow();
            deviceRepository.save(com.minton.match.notification.domain.Device.register(
                    member,
                    installationId,
                    com.minton.match.notification.domain.DevicePlatform.ANDROID,
                    null,
                    clock.instant()));
        });
    }

    private <T> List<T> inParallel(int count, Callable<T> action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new java.util.ArrayList<>();
        for (int index = 0; index < count; index++) {
            futures.add(pool.submit(() -> {
                start.await();
                return action.call();
            }));
        }
        start.countDown();
        List<T> results = new java.util.ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdownNow();
        return results;
    }
}
