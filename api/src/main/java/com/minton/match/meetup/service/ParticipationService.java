package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 참가 취소 (S10).
 *
 * <p>글 행을 잠근 뒤에 처리한다. 취소로 열린 자리를 다른 승인이 곧바로 채울 수 있어야 하고, 그 사이에 정원을 넘으면 안 된다.
 */
@Service
public class ParticipationService {

    private final MeetupRepository meetupRepository;
    private final ParticipantRepository participantRepository;
    private final Clock clock;

    public ParticipationService(
            MeetupRepository meetupRepository, ParticipantRepository participantRepository, Clock clock) {
        this.meetupRepository = meetupRepository;
        this.participantRepository = participantRepository;
        this.clock = clock;
    }

    /**
     * 참가를 취소한다 (S10). 자리가 다시 열린다.
     *
     * <p><b>시작 시각부터는 취소할 수 없다</b>(D50). 시작한 뒤에 취소할 수 있으면 노쇼를 취소로 바꿔 피할 수 있다.
     */
    @Transactional
    public Result cancel(Long memberId, Long meetupId) {
        Instant now = clock.instant();
        Meetup meetup = meetupRepository
                .findByIdForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));

        Participant participant = participantRepository
                .findFirstByMeetupIdAndMemberIdAndStatus(meetupId, memberId, ParticipationStatus.JOINED)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.PARTICIPATION_NOT_FOUND));

        if (meetup.hasStarted(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_STARTED);
        }

        boolean lateCancellation = participant.cancel(now);
        participantRepository.flush();

        int taken = participantRepository.countBySlotIdAndStatus(participant.slotId(), ParticipationStatus.JOINED);
        return new Result(participant, lateCancellation, participant.slot().capacity() - taken);
    }

    /**
     * 주최자가 참가자를 본다 (S08, A11).
     *
     * <p><b>이번 범위에서는 주최자만 볼 수 있다</b>(D46). 참가자끼리 서로를 보는 것은 S30이다.
     */
    @Transactional(readOnly = true)
    public List<Participant> findParticipants(Long hostId, Long meetupId, boolean includeCanceled) {
        Meetup meetup = meetupRepository
                .findById(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
        if (!meetup.isHostedBy(hostId)) {
            throw new BusinessException(MeetupErrorCode.NOT_HOST);
        }
        List<ParticipationStatus> statuses = includeCanceled
                ? List.of(ParticipationStatus.values())
                : List.of(ParticipationStatus.JOINED);
        return participantRepository.findAllByMeetupIdAndStatusInOrderByIdAsc(meetupId, statuses);
    }

    /**
     * 취소한 결과.
     *
     * @param seatsLeft 자리가 다시 열린 뒤 그 구간의 남은 자리
     */
    public record Result(Participant participant, boolean lateCancellation, int seatsLeft) {}
}
