package com.minton.match.notification.service;

import com.minton.match.notification.domain.Device;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationDelivery;
import com.minton.match.notification.repository.DeviceRepository;
import com.minton.match.notification.repository.NotificationDeliveryRepository;
import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.notification.service.push.PushMessage;
import com.minton.match.notification.service.push.PushSendOutcome;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 알림 발송에서 <b>데이터베이스를 건드리는 짧은 트랜잭션</b>들.
 *
 * <p>{@link NotificationDispatcher}와 따로 둔 이유가 둘이다.
 *
 * <ol>
 *   <li><b>프록시를 타야 한다.</b> 같은 객체 안에서 부르면 {@code @Transactional}이 걸리지 않는다. 그래서
 *       정기 발송이 {@code No active transaction for update or delete query}로 늘 실패했다
 *       (2027-01-02에 공통 세션이 실제 서버에서 찾음). 테스트는 바깥에서 직접 불러 프록시를 타 통과했다 —
 *       2027-W01의 상세 조립기와 같은 실수다
 *   <li><b>FCM을 기다리는 동안 트랜잭션을 쥐고 있으면 안 된다.</b> 집기와 기록을 짧은 트랜잭션 둘로 나누고,
 *       그 사이에 트랜잭션 없이 보낸다. 그래야 `보내는 중` 상태가 실제로 보이고, 5분 회수가 쓸모 있어지며,
 *       DB 연결과 행 잠금을 FCM이 느린 동안 잡고 있지 않는다
 * </ol>
 */
@Component
public class NotificationStore {

    /** {@code 보내는 중}에 멈춘 행을 회수하기까지 기다리는 시간. */
    static final Duration STALE_AFTER = Duration.ofMinutes(5);

    /** 다시 해 보는 차례. 세 번까지다. */
    private static final List<Duration> RETRY_DELAYS =
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30));

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final DeviceRepository deviceRepository;
    private final SeatAlertGate seatAlertGate;

    public NotificationStore(
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            DeviceRepository deviceRepository,
            SeatAlertGate seatAlertGate) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.deviceRepository = deviceRepository;
        this.seatAlertGate = seatAlertGate;
    }

    /**
     * 알림 하나를 집고, 보낼 것이 있으면 보낼 거리를 돌려준다. <b>짧은 트랜잭션 하나다.</b>
     *
     * <p>집기와 함께 빈자리 알림의 문(N7, N8, N13)도 여기서 본다. 미루거나 그만두는 경우는 여기서 끝난다.
     *
     * <p><b>시도 횟수는 실제로 보낼 때만 올린다.</b> 밤에 미룬 것까지 세면, 아침에 남은 차례가 줄어
     * 세 번밖에 보내지 못한다 (2027-01-02에 공통 세션이 짚음).
     *
     * @return 보낼 것이 있으면 그 거리. 집지 못했거나 여기서 끝났으면 비어 있다
     */
    @Transactional
    public Optional<Claimed> claim(Long notificationId, Instant now) {
        if (notificationRepository.claim(notificationId, now, now.minus(STALE_AFTER)) != 1) {
            return Optional.empty();
        }
        Notification notification = notificationRepository
                .findById(notificationId)
                .orElseThrow(() -> new IllegalStateException("집은 알림이 사라졌다: " + notificationId));

        SeatAlertGate.Decision decision = seatAlertGate.decide(notification, now);
        if (decision.postponeTo() != null) {
            notification.postponeTo(decision.postponeTo());
            return Optional.empty();
        }
        if (decision.skipReason() != null) {
            notification.skip(decision.skipReason());
            return Optional.empty();
        }

        List<Device> devices = deviceRepository.findAllByMemberIdOrderByUpdatedAtAsc(notification.memberId());
        if (devices.isEmpty()) {
            notification.markNoDevice();
            return Optional.empty();
        }
        Set<Long> alreadySent = new HashSet<>(deliveryRepository.findDeviceIds(notificationId));
        List<Target> targets = devices.stream()
                .filter(device -> !alreadySent.contains(device.id()))
                .map(device -> new Target(device.id(), device.installationId()))
                .toList();
        if (targets.isEmpty()) {
            // 이미 모두 보냈다. 기록을 남기기 전에 꺼졌다가 회수된 경우다
            notification.markSent(now);
            return Optional.empty();
        }

        notification.countAttempt();
        return Optional.of(new Claimed(notificationId, PushMessage.of(notification), targets));
    }

    /**
     * 보낸 결과를 남긴다. <b>짧은 트랜잭션 하나다.</b>
     *
     * <p>기기를 지우는 것은 <b>조건으로 한 번에</b> 한다. 읽어 둔 엔티티를 하나씩 지우면, 보내는 사이에
     * 로그아웃으로 그 기기가 사라졌을 때 깨지고 <b>전체가 되돌려진다</b> — 이미 간 기기의 기록도, 시도 횟수도
     * 남지 않는다 (2027-01-02에 공통 세션이 찾음).
     */
    @Transactional
    public void record(Long notificationId, List<PushSendOutcome> outcomes, Instant now) {
        Notification notification = notificationRepository.findById(notificationId).orElse(null);
        if (notification == null) {
            return;
        }
        List<Long> unregistered = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        int sent = 0;
        for (PushSendOutcome outcome : outcomes) {
            if (outcome.deviceId() == null) {
                continue;
            }
            if (outcome.sent()) {
                deliveryRepository.save(NotificationDelivery.sent(notificationId, outcome.deviceId(), now));
                sent++;
            } else if (outcome.unregistered()) {
                unregistered.add(outcome.deviceId());
            } else {
                failures.add(outcome.error());
            }
        }
        if (!unregistered.isEmpty()) {
            deviceRepository.deleteAllByIdIn(unregistered);
        }

        if (!failures.isEmpty()) {
            notification.markFailed(String.join(", ", failures), nextTryAt(notification, now));
            return;
        }
        if (sent == 0) {
            // 모두 등록이 끝난 기기였다. 아무도 받지 못했으므로 `보냄`이 아니다 —
            // 빈자리 알림이면 하루 한도에도 잘못 세어진다 (2027-01-02에 공통 세션이 짚음)
            notification.markNoDevice();
            return;
        }
        notification.markSent(now);
    }

    /**
     * 보내다 터졌다. 다시 해 볼 차례로 남긴다. 실패가 기록되지 않으면 `보내는 중`에 5분 갇힌다.
     *
     * <p><b>아직 한 번도 세지 않았으면 여기서 센다.</b> 집는 단계에서 터지면 시도 횟수가 0인 채로 오는데,
     * 그대로 두면 차례를 계산할 수 없고 <b>횟수 제한 없이 10초마다 다시 하게 된다</b>
     * (2027-01-02에 공통 세션이 코드를 보고 짚음).
     */
    @Transactional
    public void recordFailure(Long notificationId, String error, Instant now) {
        notificationRepository.findById(notificationId).ifPresent(notification -> {
            if (notification.attempts() == 0) {
                notification.countAttempt();
            }
            notification.markFailed(error, nextTryAt(notification, now));
        });
    }

    /** 다시 해 볼 시각. 차례를 다 썼으면 {@code null}이다. */
    private Instant nextTryAt(Notification notification, Instant now) {
        // 0회는 나올 수 없게 위에서 막지만, 차례를 고르는 곳에서도 한 번 더 막는다
        int attempt = Math.max(notification.attempts(), 1);
        if (attempt > RETRY_DELAYS.size()) {
            return null;
        }
        return now.plus(RETRY_DELAYS.get(attempt - 1));
    }

    /**
     * 집어서 보낼 거리.
     *
     * <p>엔티티가 아니라 값만 담는다. 트랜잭션 밖으로 엔티티를 들고 나가면 지연 로딩이 끊긴다.
     */
    public record Claimed(Long notificationId, PushMessage message, List<Target> targets) {

        public List<String> installationIds() {
            return targets.stream().map(Target::installationId).toList();
        }

        public Long deviceIdOf(String installationId) {
            return targets.stream()
                    .filter(target -> target.installationId().equals(installationId))
                    .map(Target::deviceId)
                    .findFirst()
                    .orElse(null);
        }
    }

    /** 보낼 기기 하나. */
    public record Target(Long deviceId, String installationId) {}
}
