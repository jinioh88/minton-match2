package com.minton.match.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 알림을 저장한 트랜잭션이 <b>커밋된 뒤</b> 발송기를 한 번 깨운다 (S13).
 *
 * <p>폴링만 두면 알림이 최대 10초 늦는다. 승인이나 거절은 바로 알려야 하므로 커밋 직후에 한 번 깨운다.
 *
 * <p><b>반드시 커밋 뒤여야 한다.</b> 트랜잭션 안에서 깨우면 발송기가 아직 보이지 않는 행을 찾거나, 되돌려질
 * 알림을 보낸다.
 *
 * <p><b>깨우기가 실패해도 알림은 잃지 않는다.</b> 행은 이미 저장돼 있고 폴링이 집어 간다. 그래서 여기서 나는
 * 오류는 삼키고 로그만 남긴다 — 요청을 실패시키지 않는 것이 요점이다.
 */
@Component
public class NotificationTrigger {

    private static final Logger log = LoggerFactory.getLogger(NotificationTrigger.class);

    private final NotificationDispatcher dispatcher;
    private final TaskExecutor taskExecutor;

    /**
     * 커밋 뒤에 깨울지. <b>테스트에서는 끈다.</b>
     *
     * <p>켜 두면 알림을 저장할 때마다 발송기가 딴 스레드에서 돌아, 시각을 고정해 두고 확인하는 테스트가
     * 그때그때 달라진다. 정기 실행을 테스트에서 끄는 것과 같은 이유다. 깨우는 길 자체는
     * {@code NotificationWakeTest}에서 따로 본다.
     */
    private final boolean wakeOnCommit;

    /**
     * 쓸 실행기를 이름으로 못박는다.
     *
     * <p>{@code TaskExecutor} 타입만 적으면 스케줄링이 켜진 환경에서 빈이 둘이라
     * ({@code applicationTaskExecutor}와 {@code taskScheduler}) <b>서버가 아예 뜨지 않는다.</b>
     * 테스트는 {@code test} 프로필에서 스케줄링을 끄므로 빈이 하나뿐이라 드러나지 않았다
     * (2027-01-02에 app 세션이 실제 서버를 띄워 찾음).
     *
     * <p>알림 깨우기는 짧은 일이므로 스케줄러가 아니라 <b>일반 작업 실행기</b>를 쓴다. 스케줄러를 쓰면
     * 정해진 간격으로 도는 작업들과 같은 일꾼을 다툰다.
     */
    public NotificationTrigger(
            NotificationDispatcher dispatcher,
            @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
            @Value("${app.notification.wake-on-commit:true}") boolean wakeOnCommit) {
        this.dispatcher = dispatcher;
        this.taskExecutor = taskExecutor;
        this.wakeOnCommit = wakeOnCommit;
    }

    /** 지금 트랜잭션이 커밋되면 발송기를 깨운다. 트랜잭션이 없으면 바로 깨운다. */
    public void wakeAfterCommit() {
        if (!wakeOnCommit) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            wake();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                wake();
            }
        });
    }

    private void wake() {
        try {
            taskExecutor.execute(() -> {
                try {
                    dispatcher.dispatchDue();
                } catch (RuntimeException e) {
                    log.warn("알림 발송을 깨우다 실패했다. 폴링이 다시 집는다", e);
                }
            });
        } catch (RuntimeException e) {
            log.warn("알림 발송을 맡기지 못했다. 폴링이 다시 집는다", e);
        }
    }
}
