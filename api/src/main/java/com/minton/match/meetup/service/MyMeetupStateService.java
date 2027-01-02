package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.repository.ApplicationRepository;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 모집 글 상세에 더해지는 `내 상태`를 모은다 (S07, S08, S10, D56). */
@Component
public class MyMeetupStateService {

    private final ApplicationRepository applicationRepository;
    private final ParticipantRepository participantRepository;
    private final MeetupRepository meetupRepository;
    private final Clock clock;

    public MyMeetupStateService(
            ApplicationRepository applicationRepository,
            ParticipantRepository participantRepository,
            MeetupRepository meetupRepository,
            Clock clock) {
        this.applicationRepository = applicationRepository;
        this.participantRepository = participantRepository;
        this.meetupRepository = meetupRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MyMeetupState of(Meetup meetup, MeetupViewer viewer) {
        if (!viewer.isLoggedIn()) {
            return MyMeetupState.anonymous();
        }
        Long memberId = viewer.memberId();
        Long meetupId = meetup.id();

        return new MyMeetupState(
                applicationRepository
                        .findFirstByMeetupIdAndMemberIdOrderByIdDesc(meetupId, memberId)
                        .orElse(null),
                participantRepository
                        .findFirstByMeetupIdAndMemberIdOrderByIdDesc(meetupId, memberId)
                        .orElse(null),
                applicationRepository.existsByMeetupIdAndMemberIdAndStatus(
                        meetupId, memberId, ApplicationStatus.REJECTED),
                participantRepository.existsByMeetupIdAndMemberIdAndStatus(
                        meetupId, memberId, ParticipationStatus.REMOVED_BY_HOST),
                meetup.isHostedBy(memberId)
                        ? applicationRepository.countByMeetupIdAndStatus(meetupId, ApplicationStatus.PENDING)
                        : null,
                conflictOf(meetup, memberId));
    }

    /**
     * 같은 시간에 가기로 한 모임이 있는지 (D56).
     *
     * <p>모집 중인 글에서만 본다. 마감·취소·시작한 글에서는 신청할 수 없으니 안내할 일도 없다.
     * 이미 가기로 한 쪽(`GOING`)이 기다리는 신청(`APPLIED`)보다 무겁다.
     */
    private ScheduleConflict conflictOf(Meetup meetup, Long memberId) {
        Instant now = clock.instant();
        if (!meetup.status().isOpen() || meetup.hasStarted(now)) {
            return null;
        }
        List<Long> going = meetupRepository.findGoingMeetupIdsAt(
                memberId, meetup.id(), meetup.startAt(), meetup.endAt(), now);
        if (!going.isEmpty()) {
            return ScheduleConflict.going(going.getFirst());
        }
        List<Long> applied = meetupRepository.findAppliedMeetupIdsAt(
                memberId, meetup.id(), meetup.startAt(), meetup.endAt(), now);
        return applied.isEmpty() ? ScheduleConflict.none() : ScheduleConflict.applied(applied.getFirst());
    }
}
