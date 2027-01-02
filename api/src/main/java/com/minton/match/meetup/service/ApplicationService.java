package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.ApplicationRepository;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import com.minton.match.member.domain.Member;
import com.minton.match.member.error.MemberErrorCode;
import com.minton.match.member.repository.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 신청과 승인, 거절 (S07, S08).
 *
 * <p>여기의 모든 쓰기는 <b>모집 글 행을 먼저 잠근다.</b> 정원을 세는 것과 글의 상태를 보는 것이 같은 순간을 보게 하려는 것이다. 자세한 이유는
 * {@link MeetupRepository#findByIdForUpdate}에 적었다.
 *
 * <p>잠금 경합이 날 수 있으므로 <b>트랜잭션 바깥의 {@code ConcurrencyRetry}를 거쳐 불러야 한다.</b>
 *
 * <p>승인과 거절은 잠글 글의 번호를 받는다. 번호를 여기서 읽으면 그 읽기가 스냅숏을 정해 버리기 때문에,
 * 컨트롤러가 트랜잭션 밖에서 {@link ApplicationLookup}으로 먼저 얻어 넘긴다.
 */
@Service
public class ApplicationService {

    private final MeetupRepository meetupRepository;
    private final ApplicationRepository applicationRepository;
    private final ParticipantRepository participantRepository;
    private final MemberRepository memberRepository;
    private final MeetupNotifier notifier;
    private final Clock clock;

    public ApplicationService(
            MeetupRepository meetupRepository,
            ApplicationRepository applicationRepository,
            ParticipantRepository participantRepository,
            MemberRepository memberRepository,
            MeetupNotifier notifier,
            Clock clock) {
        this.meetupRepository = meetupRepository;
        this.applicationRepository = applicationRepository;
        this.participantRepository = participantRepository;
        this.memberRepository = memberRepository;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** 신청한다 (S07). 구간은 내 급수로 서버가 정한다(D36). */
    @Transactional
    public Application apply(Long memberId, Long meetupId, String message) {
        Instant now = clock.instant();
        Meetup meetup = lock(meetupId);
        Member member = memberRepository
                .findById(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));

        checkOpenForApplying(meetup, now);
        if (meetup.isHostedBy(memberId)) {
            throw new BusinessException(MeetupErrorCode.HOST_CANNOT_APPLY);
        }
        if (!meetup.genderCondition().matches(member.gender())) {
            throw new BusinessException(MeetupErrorCode.GENDER_NOT_MATCHED);
        }
        MeetupSlot slot = meetup.slotFor(member.skillLevel())
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.NO_SLOT_FOR_MY_LEVEL));

        checkNotApplyingTwice(meetupId, memberId);
        checkSeatsLeft(slot);

        Application application = applicationRepository.save(Application.apply(meetup, slot, member, message, now));
        // 저장만 한다. 보내는 것은 발송기가 따로 한다 — 신청이 FCM을 기다리지 않는다
        applicationRepository.flush();
        notifier.applicationReceived(application, now);
        return application;
    }

    /** 승인 전에 취소한다 (S07). */
    @Transactional
    public void cancelApplication(Long memberId, Long meetupId) {
        Instant now = clock.instant();
        lock(meetupId);

        Application application = applicationRepository
                .findFirstByMeetupIdAndMemberIdAndStatus(meetupId, memberId, ApplicationStatus.PENDING)
                .orElseThrow(() -> {
                    boolean approved = participantRepository.existsByMeetupIdAndMemberIdAndStatus(
                            meetupId, memberId, ParticipationStatus.JOINED);
                    return new BusinessException(
                            approved ? MeetupErrorCode.ALREADY_APPROVED : MeetupErrorCode.APPLICATION_NOT_FOUND);
                });
        application.cancel(now);
    }

    /**
     * 승인한다 (S08). 참가자가 되고 구간의 자리가 하나 찬다.
     *
     * <p><b>글 행을 잠근 뒤에 인원을 센다.</b> 동시에 승인해도 정원을 넘지 않는다 (C3).
     */
    @Transactional
    public Application approve(Long hostId, Long applicationId, Long meetupId) {
        Instant now = clock.instant();
        // 잠금이 이 트랜잭션의 첫 조회여야 한다. 신청을 먼저 읽으면 그 시점으로 스냅숏이 굳어
        // 잠근 뒤에 세는 인원도 옛 값을 본다. 글 번호는 컨트롤러가 트랜잭션 밖에서 얻어 넘긴다
        Meetup meetup = lock(meetupId);
        Application application = findApplication(applicationId);

        checkHost(meetup, hostId);
        checkPending(application);
        checkOpenForDeciding(meetup, now);
        if (participantRepository.existsByMeetupIdAndMemberIdAndStatus(
                meetup.id(), application.memberId(), ParticipationStatus.JOINED)) {
            throw new BusinessException(MeetupErrorCode.ALREADY_PARTICIPATING);
        }
        checkSeatsLeft(application.slot());

        application.approve(now);
        participantRepository.save(Participant.fromApproved(application, now));
        notifier.applicationApproved(application, now);
        return initializeForResponse(application);
    }

    /** 거절한다 (S08). 사유는 받지 않는다 (D43). */
    @Transactional
    public Application reject(Long hostId, Long applicationId, Long meetupId) {
        Instant now = clock.instant();
        Meetup meetup = lock(meetupId);
        Application application = findApplication(applicationId);

        checkHost(meetup, hostId);
        checkPending(application);

        application.reject(now);
        notifier.applicationRejected(application, now);
        return initializeForResponse(application);
    }

    /**
     * 주최자가 신청자를 본다 (S08, A12).
     *
     * <p>주지 않으면 기다리는 신청만 돌려준다.
     */
    @Transactional(readOnly = true)
    public List<Application> findApplicants(Long hostId, Long meetupId, Collection<ApplicationStatus> statuses) {
        Meetup meetup = meetupRepository
                .findById(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
        checkHost(meetup, hostId);

        Collection<ApplicationStatus> wanted =
                statuses == null || statuses.isEmpty() ? List.of(ApplicationStatus.PENDING) : statuses;
        return applicationRepository.findAllByMeetupIdAndStatusInOrderByIdAsc(meetupId, wanted);
    }

    /**
     * 시작 시각이 지났는데 기다리고 있는 신청을 정리한다 (D37). 자동 마감과 함께 돈다.
     *
     * <p><b>읽어서 덮어쓰지 않고 조건부 갱신으로 한 번에 바꾼다.</b> 읽은 뒤 덮어쓰면, 그사이 승인되거나
     * 취소된 신청까지 만료로 바꿔 버린다. {@code status = PENDING}인 행만 바뀌므로 그런 일이 없다.
     */
    @Transactional
    public int expirePendingApplications() {
        return applicationRepository.expirePending(clock.instant());
    }

    /**
     * 응답을 만들 때 필요한 연관을 트랜잭션 안에서 미리 읽어 둔다.
     *
     * <p>쓰기에는 트랜잭션을 걸지 않으므로(잠금 경합 때 새 트랜잭션이 필요하다) 컨트롤러가 응답을 만들 때는 이미 트랜잭션이 닫혀 있다.
     * 그때 지연 로딩을 건드리면 터지므로 여기서 미리 읽는다.
     */
    private Application initializeForResponse(Application application) {
        application.member().nickname();
        application.slot().label();
        return application;
    }

    private Meetup lock(Long meetupId) {
        return meetupRepository
                .findByIdForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
    }

    private Application findApplication(Long applicationId) {
        return applicationRepository
                .findById(applicationId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.APPLICATION_NOT_FOUND));
    }

    private void checkHost(Meetup meetup, Long memberId) {
        if (!meetup.isHostedBy(memberId)) {
            throw new BusinessException(MeetupErrorCode.NOT_HOST);
        }
    }

    private void checkPending(Application application) {
        if (!application.status().isPending()) {
            throw new BusinessException(MeetupErrorCode.APPLICATION_NOT_PENDING, application.status().name());
        }
    }

    /** 신청할 수 있는 글인지. 마감, 취소, 시작한 글에는 신청할 수 없다. */
    private void checkOpenForApplying(Meetup meetup, Instant now) {
        if (meetup.status() == MeetupStatus.CANCELED) {
            throw new BusinessException(MeetupErrorCode.MEETUP_CANCELED);
        }
        if (meetup.hasStarted(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_STARTED);
        }
        if (!meetup.status().isOpen()) {
            throw new BusinessException(MeetupErrorCode.MEETUP_NOT_OPEN);
        }
    }

    /**
     * 승인할 수 있는 글인지.
     *
     * <p><b>마감된 글도 승인할 수 있다</b>(D42). 취소됐거나 이미 시작한 글은 안 된다. 시작 여부는 상태가 아니라 시각으로 본다 —
     * 자동 마감 배치가 돌기 전이라도 시작한 모임에 참가자가 생기면 안 된다 (D50).
     */
    private void checkOpenForDeciding(Meetup meetup, Instant now) {
        if (meetup.status() == MeetupStatus.CANCELED) {
            throw new BusinessException(MeetupErrorCode.MEETUP_CANCELED);
        }
        if (meetup.hasStarted(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_STARTED);
        }
    }

    /**
     * 같은 글에 두 번 신청할 수 없다.
     *
     * <p>거절당한 글(D39)과 <b>내보내진 글</b>(N5)에는 다시 신청할 수 없다. 취소했으면 다시 신청할 수 있다(D38).
     */
    private void checkNotApplyingTwice(Long meetupId, Long memberId) {
        if (participantRepository.existsByMeetupIdAndMemberIdAndStatus(
                meetupId, memberId, ParticipationStatus.JOINED)) {
            throw new BusinessException(MeetupErrorCode.ALREADY_PARTICIPATING);
        }
        if (applicationRepository.existsByMeetupIdAndMemberIdAndStatus(
                meetupId, memberId, ApplicationStatus.PENDING)) {
            throw new BusinessException(MeetupErrorCode.ALREADY_APPLIED);
        }
        if (applicationRepository.existsByMeetupIdAndMemberIdAndStatus(
                meetupId, memberId, ApplicationStatus.REJECTED)) {
            throw new BusinessException(MeetupErrorCode.APPLICATION_REJECTED);
        }
        if (participantRepository.existsByMeetupIdAndMemberIdAndStatus(
                meetupId, memberId, ParticipationStatus.REMOVED_BY_HOST)) {
            throw new BusinessException(MeetupErrorCode.REMOVED_BY_HOST);
        }
    }

    /** 구간에 자리가 남았는지. <b>글 행을 잠근 뒤에 부른다.</b> */
    private void checkSeatsLeft(MeetupSlot slot) {
        int taken = participantRepository.countBySlotIdAndStatus(slot.id(), ParticipationStatus.JOINED);
        if (taken >= slot.capacity()) {
            throw new BusinessException(MeetupErrorCode.SLOT_FULL, slot.label());
        }
    }
}
