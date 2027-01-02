package com.minton.match.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 저장된 알림을 주기적으로 보낸다 (S13).
 *
 * <p>알림은 저장되자마자 {@link NotificationTrigger}가 한 번 깨우므로 보통은 바로 나간다. 이 작업은 <b>놓친
 * 것을 집는 쪽</b>이다 — 그 깨우기가 실패했거나, 조용한 시간에 미뤄 뒀거나(N7), 다시 해 볼 차례가 된 알림이다.
 *
 * <p>두 경로 모두 조건부 갱신으로 집으므로 같은 알림이 두 번 나가지 않는다.
 *
 * <p>테스트에서는 켜지 않는다({@code SchedulingConfig}). 시각을 고정해 두고 확인하는데 배치가 끼어들면 결과를
 * 믿을 수 없다. 발송 자체는 {@link NotificationDispatcher}를 직접 불러 확인한다.
 */
@Component
public class NotificationScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationScheduler.class);

    private final NotificationDispatcher dispatcher;
    private final NotificationCleanupService cleanupService;

    public NotificationScheduler(
            NotificationDispatcher dispatcher, NotificationCleanupService cleanupService) {
        this.dispatcher = dispatcher;
        this.cleanupService = cleanupService;
    }

    @Scheduled(fixedDelayString = "PT10S")
    public void dispatchDue() {
        int handled = dispatcher.dispatchDue();
        if (handled > 0) {
            log.info("알림 {}건을 처리했다", handled);
        }
    }

    /**
     * 30일이 지난 알림 기록을 지운다 (N14).
     *
     * <p>하루에 한 번이면 된다. 발송과 따로 잡아 부른다 — 한쪽이 터져도 다른 쪽은 돌아야 한다.
     * 서버를 다시 띄우면 그때 한 번 돌고, 그다음은 하루 간격이다.
     */
    @Scheduled(fixedDelayString = "P1D")
    public void deleteOldNotifications() {
        cleanupService.deleteOld();
    }
}
