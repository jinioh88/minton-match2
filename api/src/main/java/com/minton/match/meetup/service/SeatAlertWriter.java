package com.minton.match.meetup.service;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.SeatAlertJobRepository;
import com.minton.match.meetup.repository.SeatAlertRecipientRepository;
import com.minton.match.member.domain.Member;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 빈자리가 생긴 글 하나에 대해 받을 사람을 고르고 알림을 남긴다 (S14).
 *
 * <p>{@link SeatAlertService}와 따로 둔 이유는 <b>프록시 때문</b>이다 — 같은 객체 안에서 부르면
 * {@code @Transactional}이 걸리지 않는다. 2027-01-02에 같은 실수를 세 번 해서 이제는 처음부터 나눈다.
 *
 * <p>회원을 <b>번호 순서로 이어 읽는다.</b> 한 번에 다 읽으면 회원이 늘수록 한 요청이 쥐는 양이 커진다.
 */
@Component
public class SeatAlertWriter {

    /** 한 번에 읽는 회원 수. */
    private static final int PAGE_SIZE = 200;

    private final MeetupRepository meetupRepository;
    private final SeatAlertJobRepository jobRepository;
    private final SeatAlertRecipientRepository recipientRepository;
    private final MeetupViewFactory viewFactory;
    private final MeetupNotifier notifier;

    public SeatAlertWriter(
            MeetupRepository meetupRepository,
            SeatAlertJobRepository jobRepository,
            SeatAlertRecipientRepository recipientRepository,
            MeetupViewFactory viewFactory,
            MeetupNotifier notifier) {
        this.meetupRepository = meetupRepository;
        this.jobRepository = jobRepository;
        this.recipientRepository = recipientRepository;
        this.viewFactory = viewFactory;
        this.notifier = notifier;
    }

    /**
     * 빈자리 표시 하나를 처리한다.
     *
     * @return 알림을 남긴 사람 수. 집지 못했으면 {@code -1}
     */
    @Transactional
    public int process(Long jobId, Instant now) {
        if (jobRepository.claim(jobId, now) != 1) {
            // 다른 작업이 먼저 가져갔다. 회원 전체를 두 번 훑지 않는다
            return -1;
        }
        Long meetupId = jobRepository
                .findById(jobId)
                .map(com.minton.match.meetup.domain.SeatAlertJob::meetupId)
                .orElse(null);
        if (meetupId == null) {
            return 0;
        }
        Meetup meetup = meetupRepository.findById(meetupId).orElse(null);
        if (meetup == null || !canAlert(meetup, now)) {
            return 0;
        }

        MeetupView view = viewFactory.of(meetup);
        int written = 0;
        for (MeetupSlot slot : meetup.slots()) {
            if (view.seatsLeft(slot) <= 0) {
                continue;
            }
            written += alertForSlot(meetup, slot, now);
        }
        return written;
    }

    /**
     * 알릴 수 있는 글인지 (N11).
     *
     * <p><b>마감했거나 시작한 모임은 알리지 않는다.</b> 자리가 열려도 새 신청을 받을 수 없다.
     */
    private boolean canAlert(Meetup meetup, Instant now) {
        return meetup.status() == MeetupStatus.OPEN && !meetup.hasStarted(now);
    }

    /** 이 구간에 갈 수 있는 회원에게 알린다. */
    private int alertForSlot(Meetup meetup, MeetupSlot slot, Instant now) {
        List<SkillLevel> levels = levelsIn(slot);
        int written = 0;
        Long afterId = 0L;
        while (true) {
            List<Member> page = recipientRepository.findRecipients(
                    afterId,
                    meetup.hostId(),
                    meetup.id(),
                    meetup.area(),
                    meetup.genderCondition().allowedGenders(),
                    levels,
                    Limit.of(PAGE_SIZE));
            if (page.isEmpty()) {
                return written;
            }
            for (Member receiver : page) {
                notifier.seatAvailable(meetup, slot, receiver, now);
                written++;
            }
            afterId = page.getLast().id();
            if (page.size() < PAGE_SIZE) {
                return written;
            }
        }
    }

    /** 이 구간에 드는 급수들. 데이터베이스에서 범위를 비교하는 대신 목록으로 넘긴다 — 여섯 단계뿐이다. */
    private List<SkillLevel> levelsIn(MeetupSlot slot) {
        List<SkillLevel> levels = new ArrayList<>();
        for (SkillLevel level : SkillLevel.values()) {
            if (slot.covers(level)) {
                levels.add(level);
            }
        }
        return levels;
    }
}
