package com.minton.match.notification.service;

import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.notification.service.push.PushSendOutcome;
import com.minton.match.notification.service.push.PushSender;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 저장된 알림을 실제로 보낸다 (S13).
 *
 * <p><b>요청과 따로 돈다.</b> 승인이나 수정 같은 요청은 알림을 저장만 하고 끝난다
 * ([01-overview.md](../../../../../../../../docs/architecture/01-overview.md)의 `알림`). 발송이 늦거나
 * 실패해도 그 요청이 느려지거나 실패하지 않는다.
 *
 * <p><b>세 걸음으로 나눈다 — 짧은 트랜잭션으로 집기 → 트랜잭션 밖에서 보내기 → 짧은 트랜잭션으로 기록하기.</b>
 * 한 트랜잭션에 묶으면 FCM을 기다리는 동안 DB 연결과 행 잠금을 쥐고 있고, `보내는 중` 상태가 밖에서 보이지
 * 않아 5분 회수가 쓸모없어진다. 트랜잭션을 건드리는 부분은 {@link NotificationStore}에 있다 —
 * <b>다른 빈이어야 프록시를 타 트랜잭션이 걸린다.</b>
 */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    /** 한 번에 집는 알림 수. */
    private static final int BATCH_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final NotificationStore store;
    private final PushSender pushSender;
    private final Clock clock;

    public NotificationDispatcher(
            NotificationRepository notificationRepository,
            NotificationStore store,
            PushSender pushSender,
            Clock clock) {
        this.notificationRepository = notificationRepository;
        this.store = store;
        this.pushSender = pushSender;
        this.clock = clock;
    }

    /**
     * 보낼 차례가 된 알림을 모두 보낸다.
     *
     * <p><b>하나가 터져도 뒤의 알림은 간다.</b> 반복을 통째로 두면 앞의 하나가 계속 실패할 때 뒤가 영영 나가지
     * 못한다 (2027-01-02에 공통 세션이 짚음).
     *
     * @return 이번에 처리한 알림 수
     */
    public int dispatchDue() {
        Instant now = clock.instant();
        List<Long> ids = dueIds(now);
        int handled = 0;
        for (Long id : ids) {
            try {
                if (dispatchOne(id)) {
                    handled++;
                }
            } catch (RuntimeException e) {
                log.warn("알림 {}을 보내다 실패했다. 다음 알림으로 넘어간다", id, e);
                failQuietly(id, e);
            }
        }
        return handled;
    }

    /**
     * 알림 하나를 보낸다.
     *
     * @return 내가 집어서 처리했으면 {@code true}. 다른 작업이 먼저 가져갔거나 집는 단계에서 끝났으면 {@code false}
     */
    public boolean dispatchOne(Long notificationId) {
        Instant now = clock.instant();
        Optional<NotificationStore.Claimed> claimed = store.claim(notificationId, now);
        if (claimed.isEmpty()) {
            // 집지 못했거나(다른 작업이 먼저), 미뤘거나, 그만뒀거나, 받을 기기가 없었다.
            // 어느 쪽이든 집기 트랜잭션 안에서 끝났다
            return false;
        }
        NotificationStore.Claimed work = claimed.get();

        // 트랜잭션 밖에서 보낸다. FCM이 느려도 DB 연결과 행 잠금을 쥐고 있지 않는다
        List<PushSendOutcome> outcomes = pushSender.send(work.message(), work.installationIds());

        store.record(notificationId, withDeviceIds(work, outcomes), clock.instant());
        return true;
    }

    /** 보낼 차례가 된 알림의 번호를 읽는다. 읽기만 하므로 짧은 읽기 트랜잭션이다. */
    @Transactional(readOnly = true)
    public List<Long> dueIds(Instant now) {
        return notificationRepository.findDueIds(
                now, now.minus(NotificationStore.STALE_AFTER), Limit.of(BATCH_SIZE));
    }

    /** 발송기가 돌려준 결과에 기기 번호를 붙인다. 기록은 번호로 한다. */
    private List<PushSendOutcome> withDeviceIds(
            NotificationStore.Claimed work, List<PushSendOutcome> outcomes) {
        List<PushSendOutcome> withIds = new ArrayList<>(outcomes.size());
        for (PushSendOutcome outcome : outcomes) {
            withIds.add(outcome.withDeviceId(work.deviceIdOf(outcome.installationId())));
        }
        return withIds;
    }

    /** 터진 알림을 다시 해 볼 차례로 남긴다. 이것마저 실패하면 5분 뒤 회수에 맡긴다. */
    private void failQuietly(Long notificationId, RuntimeException cause) {
        try {
            store.recordFailure(notificationId, cause.getClass().getSimpleName(), clock.instant());
        } catch (RuntimeException e) {
            log.warn("알림 {}의 실패를 적지 못했다. 5분 뒤 회수된다", notificationId, e);
        }
    }
}
