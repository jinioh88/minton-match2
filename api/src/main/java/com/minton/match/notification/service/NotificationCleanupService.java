package com.minton.match.notification.service;

import com.minton.match.notification.repository.NotificationDeliveryRepository;
import com.minton.match.notification.repository.NotificationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 보낸 알림 기록을 지운다 (N14).
 *
 * <p><b>30일 뒤에 지운다. 탈퇴하면 바로 지운다.</b> 기간은 개인정보 처리방침에도 적혀 있다.
 *
 * <p>기기에 보낸 기록({@code notification_delivery})을 먼저 지우고 알림을 지운다. 차례가 바뀌면 가리키는
 * 곳이 없는 기록이 남는다.
 *
 * <p>한 번에 다 지우지 않고 <b>묶음으로 나눠</b> 지운다. 30일치가 한꺼번에 쌓인 첫 실행에서 큰 트랜잭션이
 * 오래 잠그지 않게 하려는 것이다.
 *
 * <p><b>묶음마다의 트랜잭션은 {@code TransactionTemplate}으로 직접 연다.</b> {@code @Transactional}을 붙인
 * 메서드를 같은 객체 안에서 부르면 프록시를 타지 않아 트랜잭션이 걸리지 않는다. 2027-01-02에만 이 실수를
 * 세 번 했다(상세 조립기, 알림 발송기, 여기). <b>한 클래스 안에서 반복과 트랜잭션이 만나면 경계를 코드에
 * 드러내는 쪽이 낫다</b> — 어노테이션은 붙어 있어도 걸리지 않을 수 있지만, 이것은 보이는 대로 돈다.
 */
@Service
public class NotificationCleanupService {

    private static final Logger log = LoggerFactory.getLogger(NotificationCleanupService.class);

    /** 보낸 기록을 남겨 두는 기간 (N14). */
    static final Duration KEEP = Duration.ofDays(30);

    /** 한 번에 지우는 수. */
    private static final int BATCH_SIZE = 500;

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public NotificationCleanupService(
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            TransactionTemplate transactionTemplate,
            Clock clock) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /**
     * 30일이 지난 기록을 지운다 (N14).
     *
     * @return 지운 알림 수
     */
    public int deleteOld() {
        Instant before = clock.instant().minus(KEEP);
        int deleted = 0;
        while (true) {
            Integer batch = transactionTemplate.execute(status -> deleteBatchOlderThan(before));
            deleted += batch == null ? 0 : batch;
            if (batch == null || batch < BATCH_SIZE) {
                break;
            }
        }
        if (deleted > 0) {
            log.info("30일이 지난 알림 기록 {}건을 지웠다", deleted);
        }
        return deleted;
    }

    /**
     * 탈퇴한 회원의 기록을 지운다 (N14).
     *
     * <p>탈퇴(S21)를 만들 때 여기를 부른다. 아직 탈퇴가 없어 부르는 곳이 없지만, N14가 정한 것이라 함께 둔다.
     */
    @Transactional
    public int deleteAllOf(Long memberId) {
        // 한 회원의 알림은 많아야 수십 건이라 한 번에 지운다. 묶음으로 나눌 이유가 없다
        List<Long> ids = notificationRepository.findIdsOfMember(memberId);
        if (ids.isEmpty()) {
            return 0;
        }
        deliveryRepository.deleteAllOfNotifications(ids);
        return notificationRepository.deleteAllByIdIn(ids);
    }

    /**
     * 묶음 하나를 지운다. <b>부르는 쪽이 트랜잭션을 연다.</b>
     *
     * <p>여기에 {@code @Transactional}을 붙이지 않는 이유는, 같은 객체 안에서 불러 프록시를 타지 않기
     * 때문이다. 붙여 두면 걸린 줄 알고 넘어가게 된다.
     */
    int deleteBatchOlderThan(Instant before) {
        List<Long> ids = notificationRepository.findIdsCreatedBefore(before, Limit.of(BATCH_SIZE));
        if (ids.isEmpty()) {
            return 0;
        }
        // 보낸 기록을 먼저 지운다. 차례가 바뀌면 가리키는 곳이 없는 기록이 남는다
        deliveryRepository.deleteAllOfNotifications(ids);
        return notificationRepository.deleteAllByIdIn(ids);
    }
}
