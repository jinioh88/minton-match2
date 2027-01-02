package com.minton.match.meetup.service;

import com.minton.match.common.support.Kst;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 하나의 전날 안내를 남긴다 (N6). <b>짧은 트랜잭션 하나다.</b>
 *
 * <p>{@link MeetupReminderService}와 따로 둔 이유는 {@code NotificationStore}와 같다 — <b>같은 객체 안에서
 * 부르면 프록시를 타지 않아 {@code @Transactional}이 걸리지 않는다.</b>
 *
 * <p>글마다 트랜잭션을 나누면 <b>하나의 오류가 나머지 안내를 되돌리지 않는다.</b> 그리고 <b>모집 글 행을 잠근
 * 뒤에</b> 취소 여부를 다시 보므로, 취소와 겹쳐도 취소된 모임의 안내가 남지 않는다
 * (2027-01-02에 공통 세션이 짚음).
 */
@Component
public class MeetupReminderWriter {

    /** 안내를 보내는 시각 (한국 시간). */
    static final LocalTime REMIND_AT = LocalTime.of(20, 0);

    private final MeetupRepository meetupRepository;
    private final ParticipantRepository participantRepository;
    private final MeetupNotifier notifier;

    public MeetupReminderWriter(
            MeetupRepository meetupRepository,
            ParticipantRepository participantRepository,
            MeetupNotifier notifier) {
        this.meetupRepository = meetupRepository;
        this.participantRepository = participantRepository;
        this.notifier = notifier;
    }

    /**
     * 안내할 차례면 알림을 남긴다.
     *
     * @return 안내했으면 {@code true}
     */
    @Transactional
    public boolean remind(Long meetupId, Instant now) {
        // 잠금이 이 트랜잭션의 첫 조회여야 한다 (ADR 0004). 그래야 잠근 뒤에 보는 상태가 지금 값이다
        Meetup meetup = meetupRepository.findByIdForUpdate(meetupId).orElse(null);
        if (meetup == null || meetup.status() == MeetupStatus.CANCELED || meetup.hasStarted(now)) {
            return false;
        }

        Instant remindAt = remindAt(meetup);
        if (!inWindow(meetup, now, remindAt)) {
            return false;
        }

        // 저녁 8시까지 참가가 확정된 사람만 센다 (N6). 그 뒤에 승인된 사람에게는 보내지 않는다 —
        // 승인 알림을 받고 몇 분 뒤 또 보내는 꼴이다 (D59와 같은 이유)
        List<Participant> joined =
                participantRepository.findAllByMeetupIdAndStatus(meetupId, ParticipationStatus.JOINED).stream()
                        .filter(participant -> !participant.joinedAt().isAfter(remindAt))
                        .toList();
        if (joined.isEmpty()) {
            // 그런 참가자가 없으면 주최자에게도 보내지 않는다 (N6)
            return false;
        }

        notifier.meetupReminder(meetup, meetup.host(), now);
        for (Participant participant : joined) {
            notifier.meetupReminder(meetup, participant.member(), now);
        }
        return true;
    }

    /**
     * 지금이 안내를 보낼 때인지.
     *
     * <p><b>한국 날짜로 시작 전날일 때만 보낸다.</b> 저녁 8시부터 그날 자정까지다. 8시가 지났는지만 보면
     * <b>모임 당일에도 `내일 모임이 있어요`가 간다</b> — 당일 오전에 승인된 참가자나, 전날 밤부터 꺼져 있다가
     * 당일에 켜진 서버가 그렇다 (2027-01-02에 공통 세션이 찾음).
     *
     * <p>자정까지 열어 두는 것은 <b>서버가 잠깐 꺼졌을 때 늦게라도 보내기 위해서다.</b> 그날을 넘기면
     * 보내지 않는다 — 당일 아침에 "내일"이라고 알리는 것보다 안 보내는 쪽이 낫다.
     */
    private boolean inWindow(Meetup meetup, Instant now, Instant remindAt) {
        if (now.isBefore(remindAt)) {
            return false;
        }
        Instant dayEnd = Kst.startOfDay(Kst.dateOf(meetup.startAt()));
        return now.isBefore(dayEnd);
    }

    /** 이 모임의 안내 시각 — <b>시작 전날 저녁 8시</b> (한국 시간). */
    static Instant remindAt(Meetup meetup) {
        return Kst.dateOf(meetup.startAt())
                .minusDays(1)
                .atTime(REMIND_AT)
                .atZone(Kst.ZONE)
                .toInstant();
    }
}
