package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.repository.MeetupRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 전 안내 (N6).
 *
 * <p><b>시작 전날 저녁 8시에 한 번.</b> 주최자와 <b>그때까지 참가가 확정된 사람</b>에게 보내고, 그런 참가자가
 * 없으면 주최자에게도 보내지 않는다 — 혼자 올려 둔 글에 알림이 갈 이유가 없다.
 *
 * <p>보내지 않는 경우가 셋이다.
 *
 * <ul>
 *   <li><b>한국 날짜로 시작 전날이 아닐 때</b>. 당일에는 보내지 않는다 — `내일 모임이 있어요`가 거짓말이 된다
 *   <li><b>저녁 8시가 이미 지난 뒤에 올라온 모임</b> (D59). 방금 승인 알림을 받은 사람에게 또 보내는 꼴이다
 *   <li><b>저녁 8시 뒤에 승인된 사람</b>. 위와 같은 이유다
 * </ul>
 *
 * <p>두 번 가지 않는 것은 중복 방지 값이 지킨다 — {@code 종류:회원:글:시작 날짜}. 그래서 1분마다 돌아도 한
 * 번만 나간다. <b>다만 그것만으로는 늦게 들어온 사람을 막지 못한다</b> — 값이 회원마다 따로이기 때문이다.
 * 그래서 시각으로도 가린다.
 *
 * <p><b>글마다 트랜잭션을 나눈다</b>({@link MeetupReminderWriter}). 하나의 오류가 나머지 안내를 되돌리지
 * 않고, 모집 글 행을 잠근 뒤 취소 여부를 다시 본다.
 */
@Service
public class MeetupReminderService {

    private static final Logger log = LoggerFactory.getLogger(MeetupReminderService.class);

    /**
     * 후보로 읽을 범위.
     *
     * <p>안내(전날 20시)와 시작 사이가 가장 먼 경우는 다음 날 23시 30분에 시작하는 모임이라 약 27시간 30분이다.
     * 넉넉히 28시간을 읽고 {@link MeetupReminderWriter}가 가린다.
     */
    private static final Duration LOOKAHEAD = Duration.ofHours(28);

    private final MeetupRepository meetupRepository;
    private final MeetupReminderWriter writer;
    private final Clock clock;

    public MeetupReminderService(
            MeetupRepository meetupRepository, MeetupReminderWriter writer, Clock clock) {
        this.meetupRepository = meetupRepository;
        this.writer = writer;
        this.clock = clock;
    }

    /**
     * 안내할 차례가 된 모임에 알림을 남긴다.
     *
     * <p><b>하나가 터져도 나머지는 간다.</b>
     *
     * @return 이번에 안내한 모임 수
     */
    public int remindUpcoming() {
        Instant now = clock.instant();
        int reminded = 0;
        for (Long meetupId : candidateIds(now)) {
            try {
                if (writer.remind(meetupId, now)) {
                    reminded++;
                }
            } catch (RuntimeException e) {
                // 잠금 경합이면 다음 차례(1분 뒤)에 다시 본다. 안내는 자정까지 열려 있다
                log.info("모임 {}의 안내를 미룬다: {}", meetupId, e.getClass().getSimpleName());
            }
        }
        return reminded;
    }

    /** 곧 시작하는 글의 번호. 읽기만 하는 짧은 트랜잭션이다. */
    @Transactional(readOnly = true)
    public List<Long> candidateIds(Instant now) {
        return meetupRepository.findStartingBetween(now, now.plus(LOOKAHEAD)).stream()
                .map(Meetup::id)
                .toList();
    }
}
