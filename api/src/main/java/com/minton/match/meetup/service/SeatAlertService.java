package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.SeatAlertJob;
import com.minton.match.meetup.repository.SeatAlertJobRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 빈자리 알림 (S14, B8, N11, N13).
 *
 * <p>자리가 열리는 곳은 넷이다 — <b>새 글, 참가 취소, 내보내기, 글 수정.</b> 그 쓰기들은 {@link SeatAlertJob}
 * 행 하나만 남기고, 받을 사람은 여기서 고른다. 회원 전체를 훑는 일을 모집 글 행을 잠근 트랜잭션 안에서 하면
 * 승인이 그만큼 기다리게 된다.
 *
 * <p>수정은 <b>구간·성별 조건·동네·일시 가운데 하나라도 바뀌면</b> 남긴다(N11). "넓어졌는지"를 따지지 않는
 * 이유는, 중복 방지(N13)가 어차피 받은 적 있는 사람을 거르고 좁아진 변경이면 받을 사람이 아무도 남지 않기
 * 때문이다.
 *
 * <p>조용한 시간(N7)과 하루 한도(N8, N13)는 여기서 보지 않는다. <b>보낼 때마다</b> 봐야 해서 발송기 쪽의
 * 문({@code SeatAlertGate})이 본다.
 */
@Service
public class SeatAlertService {

    private static final Logger log = LoggerFactory.getLogger(SeatAlertService.class);

    /** 한 번에 처리하는 표시 수. */
    private static final int BATCH_SIZE = 20;

    /** 처리한 표시를 남겨 두는 기간. 쌓아 둘 이유가 없다. */
    private static final Duration KEEP_PROCESSED = Duration.ofDays(7);

    private final SeatAlertJobRepository jobRepository;
    private final SeatAlertWriter writer;
    private final Clock clock;

    public SeatAlertService(
            SeatAlertJobRepository jobRepository, SeatAlertWriter writer, Clock clock) {
        this.jobRepository = jobRepository;
        this.writer = writer;
        this.clock = clock;
    }

    /**
     * 자리가 열렸다고 남긴다. <b>자리를 연 쓰기의 트랜잭션에서 부른다.</b>
     *
     * <p>행 하나만 만들므로 글을 오래 쥐지 않는다.
     */
    public void seatOpened(Long meetupId, Instant now) {
        jobRepository.save(SeatAlertJob.of(meetupId, now));
    }

    /**
     * 남은 표시를 처리해 알림을 남긴다.
     *
     * <p><b>하나가 터져도 나머지는 처리한다.</b>
     *
     * @return 이번에 처리한 표시 수
     */
    public int processPending() {
        Instant now = clock.instant();
        int processed = 0;
        for (Long jobId : todoIds()) {
            try {
                if (writer.process(jobId, now) >= 0) {
                    processed++;
                }
            } catch (RuntimeException e) {
                log.warn("빈자리 표시 {}을 처리하다 실패했다. 다음으로 넘어간다", jobId, e);
            }
        }
        return processed;
    }

    /** 처리한 지 오래된 표시를 지운다. */
    @Transactional
    public int deleteOldProcessed() {
        return jobRepository.deleteProcessedBefore(clock.instant().minus(KEEP_PROCESSED));
    }

    /**
     * 아직 처리하지 않은 표시의 번호.
     *
     * <p><b>{@code @Transactional}을 붙이지 않는다.</b> {@code processPending()}이 같은 객체 안에서 부르므로
     * 붙여도 프록시를 타지 않는다. 읽기 한 번이라 없어도 되지만, <b>붙어 있으면 걸린 줄 알게 된다</b> —
     * 2027-01-02에 그 착각으로 발송기가 돌지 않았다.
     */
    public List<Long> todoIds() {
        return jobRepository.findTodoIds(Limit.of(BATCH_SIZE));
    }
}
