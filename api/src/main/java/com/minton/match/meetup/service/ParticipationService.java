package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.domain.RemovalReason;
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
    private final MeetupNotifier notifier;
    private final SeatAlertService seatAlerts;
    private final Clock clock;

    public ParticipationService(
            MeetupRepository meetupRepository,
            ParticipantRepository participantRepository,
            MeetupNotifier notifier,
            SeatAlertService seatAlerts,
            Clock clock) {
        this.meetupRepository = meetupRepository;
        this.participantRepository = participantRepository;
        this.notifier = notifier;
        this.seatAlerts = seatAlerts;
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
        // 주최자에게 알린다 (S10의 남은 완료 조건). 승인 전의 신청 취소는 알리지 않는다 (N12)
        notifier.participantCanceled(participant, now);

        int taken = participantRepository.countBySlotIdAndStatus(participant.slotId(), ParticipationStatus.JOINED);
        int seatsLeft = participant.slot().capacity() - taken;
        openSeat(meetup, participant.slot(), seatsLeft, now);
        return new Result(participant, lateCancellation, seatsLeft);
    }

    /**
     * 주최자가 참가자를 내보낸다 (C11, N4, N5).
     *
     * <p><b>글 번호는 부르는 쪽이 먼저 얻어 넘긴다</b>({@link ParticipantLookup}). 이 트랜잭션의 첫 조회는 모집 글 행을
     * 잠그는 조회여야 한다(ADR 0004).
     *
     * <p>시작 전까지만 할 수 있다(N5). <b>마감한 글에서는 할 수 있다</b> — 마감은 새 신청을 받지 않는 것이다. 취소한 글에서는 할 수 없다.
     *
     * <p>자리가 다시 열리고, <b>상대의 취소나 노쇼 기록에는 남지 않는다</b>(C11).
     *
     * @param meetupId {@link ParticipantLookup}이 미리 얻어 온 글 번호
     */
    @Transactional
    public RemovalResult remove(Long hostId, Long meetupId, Long participantId, RemovalReason reason) {
        Instant now = clock.instant();
        Meetup meetup = meetupRepository
                .findByIdForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
        if (!meetup.isHostedBy(hostId)) {
            throw new BusinessException(MeetupErrorCode.NOT_HOST);
        }
        if (meetup.status() == com.minton.match.meetup.domain.MeetupStatus.CANCELED) {
            throw new BusinessException(MeetupErrorCode.MEETUP_CANCELED);
        }
        if (meetup.hasStarted(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_STARTED);
        }

        // 글을 잠근 뒤에 읽는다. 먼저 읽으면 그 읽기가 스냅숏을 정해 잠금이 무력해진다
        Participant participant = participantRepository
                .findById(participantId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.PARTICIPANT_NOT_FOUND));
        if (!meetupId.equals(participant.meetupId())) {
            throw new BusinessException(MeetupErrorCode.PARTICIPANT_NOT_FOUND, "다른 글의 참가");
        }
        if (!participant.status().isJoined()) {
            throw new BusinessException(
                    MeetupErrorCode.PARTICIPANT_NOT_JOINED, participant.status().name());
        }

        participant.removeByHost(reason, now);
        participantRepository.flush();
        notifier.participantRemoved(participant, now);

        int taken = participantRepository.countBySlotIdAndStatus(participant.slotId(), ParticipationStatus.JOINED);
        int seatsLeft = participant.slot().capacity() - taken;
        openSeat(meetup, participant.slot(), seatsLeft, now);
        return new RemovalResult(participant, seatsLeft);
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
     * 자리가 하나 열렸다 (N11). 찼던 자리면 세대를 올린다 (N13).
     *
     * <p><b>세대를 올리는 것은 정말 0에서 1이 됐을 때뿐이다.</b> 남은 자리가 1이라는 것은 방금 돌려준 그
     * 한 칸이 전부라는 뜻이니 그 전에는 0이었다. 자리가 원래 남아 있었으면 같은 자리를 반복해서 알리게 되므로
     * 올리지 않는다.
     *
     * <p>받을 사람은 여기서 고르지 않는다. 글 행을 잠근 채 회원 전체를 훑으면 승인이 그만큼 기다린다.
     */
    private void openSeat(Meetup meetup, MeetupSlot slot, int seatsLeft, Instant now) {
        if (seatsLeft == 1) {
            slot.markReopened();
        }
        seatAlerts.seatOpened(meetup.id(), now);
    }

    /**
     * 취소한 결과.
     *
     * @param seatsLeft 자리가 다시 열린 뒤 그 구간의 남은 자리
     */
    public record Result(Participant participant, boolean lateCancellation, int seatsLeft) {}

    /**
     * 내보낸 결과.
     *
     * @param seatsLeft 자리가 다시 열린 뒤 그 구간의 남은 자리
     */
    public record RemovalResult(Participant participant, int seatsLeft) {}
}
