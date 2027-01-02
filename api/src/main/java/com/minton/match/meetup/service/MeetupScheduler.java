package com.minton.match.meetup.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 모임 쪽의 주기 작업 — 자동 마감(B6, D32), 모임 전 안내(N6), 빈자리 알림(S14).
 *
 * <p>하나로 묶은 이유는 서버가 하나이고 둘 다 1분 간격이라서다. 서로 영향을 주지 않도록 따로 잡아 부르고,
 * 한쪽이 터져도 다른 쪽은 돈다.
 *
 * <p>조회에서도 시작 시각이 지난 글을 빼므로, 이 작업이 조금 늦어도 목록에 보이지 않는다. 상태를 바꾸는 것은 내 모임 화면(S12)과 뒤의 기능이 상태로
 * 판단하기 때문이다.
 *
 * <p>서버가 하나라 별도 스케줄러를 두지 않는다. 서버를 늘리면 두 대가 같은 일을 하게 되므로 그때 다시 본다.
 */
@Component
public class MeetupScheduler {

    private static final Logger log = LoggerFactory.getLogger(MeetupScheduler.class);

    private final MeetupService meetupService;
    private final ApplicationService applicationService;
    private final MeetupReminderService reminderService;
    private final SeatAlertService seatAlertService;

    public MeetupScheduler(
            MeetupService meetupService,
            ApplicationService applicationService,
            MeetupReminderService reminderService,
            SeatAlertService seatAlertService) {
        this.meetupService = meetupService;
        this.applicationService = applicationService;
        this.reminderService = reminderService;
        this.seatAlertService = seatAlertService;
    }

    /**
     * 시작한 글을 마감하고, 그 글에서 기다리던 신청을 정리한다 (B6, D37).
     *
     * <p>신청을 정리하지 않으면 신청자의 `내 모임`에 영원히 `승인 대기 중`으로 남는다.
     *
     * <p>이 작업이 늦어도 시작한 모임에 참가자가 생기지는 않는다. 승인은 상태가 아니라 <b>시작 시각</b>으로 막기 때문이다 (D50).
     */
    @Scheduled(fixedDelayString = "PT1M")
    public void closeStartedMeetups() {
        int closed = meetupService.closeStartedMeetups();
        if (closed > 0) {
            log.info("시작 시각이 지난 모집 글 {}건을 마감했다", closed);
        }
        int expired = applicationService.expirePendingApplications();
        if (expired > 0) {
            log.info("시작 시각이 지난 글의 신청 {}건을 만료로 바꿨다", expired);
        }
    }

    /**
     * 내일 모임이 있는 사람에게 안내한다 (N6).
     *
     * <p>마감과 따로 부른다. 한쪽이 터져도 다른 쪽은 돌아야 한다. 두 번 가지 않는 것은 중복 방지 값이
     * 지키므로 1분마다 돌아도 괜찮다.
     */
    @Scheduled(fixedDelayString = "PT1M")
    public void remindUpcomingMeetups() {
        int reminded = reminderService.remindUpcoming();
        if (reminded > 0) {
            log.info("내일 모임 {}건을 안내했다", reminded);
        }
    }

    /**
     * 빈자리가 생긴 글의 알림을 남긴다 (S14, N11).
     *
     * <p><b>10초마다 본다.</b> 자리는 금방 다시 차므로 늦게 알리면 가 봐야 자리가 없다. 회원 전체를 훑는 일을
     * 자리를 연 요청이 기다리지 않게 하려고 따로 돌린다.
     */
    @Scheduled(fixedDelayString = "PT10S")
    public void processSeatAlerts() {
        int processed = seatAlertService.processPending();
        if (processed > 0) {
            log.info("빈자리 표시 {}건을 처리했다", processed);
        }
    }

    /** 처리한 빈자리 표시를 지운다. 쌓아 둘 이유가 없다. */
    @Scheduled(fixedDelayString = "P1D")
    public void deleteOldSeatAlertJobs() {
        int deleted = seatAlertService.deleteOldProcessed();
        if (deleted > 0) {
            log.info("처리한 빈자리 표시 {}건을 지웠다", deleted);
        }
    }
}
