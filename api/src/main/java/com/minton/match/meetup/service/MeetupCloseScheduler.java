package com.minton.match.meetup.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 시작 시각이 지난 모집 글을 자동으로 마감한다 (B6, D32).
 *
 * <p>조회에서도 시작 시각이 지난 글을 빼므로, 이 작업이 조금 늦어도 목록에 보이지 않는다. 상태를 바꾸는 것은 내 모임 화면(S12)과 뒤의 기능이 상태로
 * 판단하기 때문이다.
 *
 * <p>서버가 하나라 별도 스케줄러를 두지 않는다. 서버를 늘리면 두 대가 같은 일을 하게 되므로 그때 다시 본다.
 */
@Component
public class MeetupCloseScheduler {

    private static final Logger log = LoggerFactory.getLogger(MeetupCloseScheduler.class);

    private final MeetupService meetupService;

    public MeetupCloseScheduler(MeetupService meetupService) {
        this.meetupService = meetupService;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void closeStartedMeetups() {
        int closed = meetupService.closeStartedMeetups();
        if (closed > 0) {
            log.info("시작 시각이 지난 모집 글 {}건을 마감했다", closed);
        }
    }
}
