package com.minton.match.meetup.service;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.reference.Area;
import com.minton.match.common.support.Kst;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.error.MeetupDuplicatedException;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.ApplicationRepository;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import com.minton.match.meetup.repository.MeetupSearchRepository;
import com.minton.match.member.domain.Member;
import com.minton.match.member.error.MemberErrorCode;
import com.minton.match.member.repository.MemberRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 모집 글 올리기, 찾기, 상세 (S03~S06). */
@Service
public class MeetupService {

    private final MeetupRepository meetupRepository;
    private final MeetupSearchRepository meetupSearchRepository;
    private final MemberRepository memberRepository;
    private final ApplicationRepository applicationRepository;
    private final ParticipantRepository participantRepository;
    private final MeetupPolicy policy;
    private final MeetupUpdater updater;
    private final MeetupNotifier notifier;
    private final SeatAlertService seatAlerts;
    private final Clock clock;

    public MeetupService(
            MeetupRepository meetupRepository,
            MeetupSearchRepository meetupSearchRepository,
            MemberRepository memberRepository,
            ApplicationRepository applicationRepository,
            ParticipantRepository participantRepository,
            MeetupPolicy policy,
            MeetupUpdater updater,
            MeetupNotifier notifier,
            SeatAlertService seatAlerts,
            Clock clock) {
        this.meetupRepository = meetupRepository;
        this.meetupSearchRepository = meetupSearchRepository;
        this.memberRepository = memberRepository;
        this.applicationRepository = applicationRepository;
        this.participantRepository = participantRepository;
        this.policy = policy;
        this.updater = updater;
        this.notifier = notifier;
        this.seatAlerts = seatAlerts;
        this.clock = clock;
    }

    /**
     * 모집 글을 올린다 (S03).
     *
     * <p>잠금 경합이 날 수 있으므로 <b>트랜잭션 바깥의 {@code ConcurrencyRetry}를 거쳐 불러야 한다.</b>
     */
    @Transactional
    public Meetup create(Long memberId, MeetupCreateCommand command) {
        Instant now = clock.instant();
        policy.checkSchedule(command.startAt(), command.endAt(), now);
        Area area = findArea(command.areaCode());
        // 같은 글인지 보는 값과 저장하는 값은 반드시 같아야 한다. 다르면 끝에 공백 하나로 중복 막기가 뚫린다(D35)
        String placeName = policy.checkPlaceName(command.placeName());

        // 글 수 제한과 같은 글 확인은 회원 행을 잠근 뒤에 해야 동시 요청에서도 지켜진다(D30, D35).
        Member host = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));

        meetupRepository
                .findFirstByHostIdAndStatusAndStartAtAndAreaAndPlaceName(
                        memberId, MeetupStatus.OPEN, command.startAt(), area, placeName)
                .ifPresent(existing -> {
                    throw new MeetupDuplicatedException(existing.id());
                });
        if (meetupRepository.countByHostIdAndStatus(memberId, MeetupStatus.OPEN) >= MeetupPolicy.MAX_OPEN_MEETUPS) {
            throw new BusinessException(MeetupErrorCode.MEETUP_LIMIT_EXCEEDED, "모집 중인 글이 한도만큼 있음");
        }

        Meetup meetup = Meetup.open(
                host,
                command.type(),
                command.startAt(),
                command.endAt(),
                area,
                placeName,
                command.genderCondition() == null ? GenderCondition.ANY : command.genderCondition(),
                matchTypes(command.matchTypes()),
                command.feeWon(),
                normalizeDescription(command.description()),
                now);
        addSlots(meetup, command.slots());
        addReservedMembers(meetup, command.reservedMembers());
        Meetup saved = meetupRepository.save(meetup);
        // 새 글도 빈자리다 (N11). 받을 사람은 별도 작업이 고른다
        seatAlerts.seatOpened(saved.id(), now);
        return saved;
    }

    /** 모집 글 하나 (S05, S06). 취소된 글도 상태를 설명할 수 있도록 돌려준다(D31). */
    @Transactional(readOnly = true)
    public Meetup get(Long meetupId) {
        return meetupRepository
                .findById(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
    }

    /**
     * 조건에 맞는 모집 글을 찾는다 (S04).
     *
     * <p>정렬은 내 급수로 갈 수 있는 글 먼저, 그다음 시작 시각 순서다(D23). 두 묶음을 차례로 가져오고, 앞 묶음이 끝나면 다음 묶음으로 이어
     * 붙여 한 쪽을 채운다.
     */
    @Transactional(readOnly = true)
    public MeetupPage find(MeetupSearchConditions conditions, String encodedCursor, Integer requestedSize) {
        Instant now = clock.instant();
        int size = policy.pageSize(requestedSize);
        MeetupCursor cursor = encodedCursor == null ? null : MeetupCursor.decode(encodedCursor);

        List<Boolean> phases = phases(conditions);
        int startPhase = cursor == null ? 0 : phaseIndex(phases, cursor);

        List<Meetup> items = new ArrayList<>(size);
        Boolean lastPhase = phases.get(startPhase);
        for (int index = startPhase; index < phases.size() && items.size() < size; index++) {
            Boolean forMe = phases.get(index);
            // 자리표는 그 자리표를 만든 묶음에서만 쓴다. 다음 묶음은 처음부터 읽는다.
            MeetupCursor phaseCursor = index == startPhase ? cursor : null;
            List<Meetup> found =
                    meetupSearchRepository.find(conditions, now, forMe, phaseCursor, size - items.size());
            items.addAll(found);
            if (!found.isEmpty()) {
                lastPhase = forMe;
            }
        }

        return new MeetupPage(items, nextCursor(items, size, lastPhase));
    }

    /** 모임이 있는 날과 그날의 글 수 (S04). */
    @Transactional(readOnly = true)
    public List<MeetupSearchRepository.DateCount> calendar(MeetupSearchConditions conditions) {
        long days = java.time.temporal.ChronoUnit.DAYS.between(conditions.from(), conditions.to()) + 1;
        if (days > MeetupPolicy.MAX_CALENDAR_DAYS) {
            throw new BusinessException(MeetupErrorCode.DATE_RANGE_TOO_WIDE, days + "일");
        }
        Boolean forMe = conditions.onlyForMe() ? Boolean.TRUE : null;
        return meetupSearchRepository.countByDate(conditions, clock.instant(), forMe);
    }

    /**
     * 주최자가 글을 고친다 (S11의 나머지).
     *
     * <p>잠금 경합이 날 수 있으므로 <b>트랜잭션 바깥의 {@code ConcurrencyRetry}를 거쳐 불러야 한다.</b>
     *
     * <p><b>첫 조회가 모집 글 행을 잠그는 조회다</b>(ADR 0004). 신청과 참가는 잠근 뒤에 읽는다. 먼저 읽으면
     * {@code REPEATABLE READ}에서 잠그기 전 시점의 인원을 세게 되어, 인원을 줄이는 수정이 이미 승인된 사람을 보지 못한다.
     */
    @Transactional
    public MeetupUpdateResult update(Long hostId, Long meetupId, MeetupUpdateCommand command) {
        Instant now = clock.instant();
        Meetup meetup = lockAsHost(hostId, meetupId);
        MeetupUpdateResult result = updater.update(meetup, command, now);

        // 일시·동네·장소가 바뀔 때만 알린다 (B4). 참가비와 설명, 인원이 바뀐 것은 화면에서만 보여준다.
        // 판이 오르지 않았으면(같은 내용 다시 저장) 여기까지 오지 않는다
        if (!result.notifiableFields().isEmpty()) {
            List<Application> pending =
                    applicationRepository.findAllByMeetupIdAndStatus(meetupId, ApplicationStatus.PENDING);
            List<Participant> joined =
                    participantRepository.findAllByMeetupIdAndStatus(meetupId, ParticipationStatus.JOINED);
            notifyAll(
                    meetup,
                    pending,
                    joined,
                    receiver -> notifier.meetupUpdated(meetup, receiver, result.notifiableFields(), now));
        }
        // 구간·성별 조건·동네·일시가 바뀌면 새로 갈 수 있게 된 사람이 있을 수 있다 (N11)
        if (result.changed() && result.seatConditionsTouched()) {
            seatAlerts.seatOpened(meetupId, now);
        }
        return result;
    }

    /**
     * 주최자가 마감한다 (S11). <b>되돌릴 수 없다.</b>
     *
     * <p>받아 둔 신청은 그대로 두고 승인할 수 있다(D42). 마감은 새 신청을 받지 않는 것이다.
     */
    @Transactional
    public Meetup close(Long hostId, Long meetupId) {
        Meetup meetup = lockAsHost(hostId, meetupId);
        if (!meetup.status().isOpen()) {
            throw new BusinessException(MeetupErrorCode.MEETUP_NOT_OPEN, meetup.status().name());
        }
        meetup.close();
        return meetup;
    }

    /**
     * 주최자가 취소한다 (S11). <b>되돌릴 수 없다.</b>
     *
     * <p>기다리는 신청과 참가 중인 사람을 모두 {@code CANCELED_BY_HOST}로 바꾼다(D41).
     * <b>참가자의 늦은 취소로는 기록하지 않는다</b> — 주최자가 취소한 것이다.
     *
     * <p><b>시작 시각부터는 취소할 수 없다</b>(D50).
     */
    @Transactional
    public CancellationResult cancel(Long hostId, Long meetupId) {
        Instant now = clock.instant();
        Meetup meetup = lockAsHost(hostId, meetupId);
        if (meetup.status() == MeetupStatus.CANCELED) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_CANCELED);
        }
        if (meetup.hasStarted(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_STARTED);
        }

        List<Application> pending =
                applicationRepository.findAllByMeetupIdAndStatus(meetupId, ApplicationStatus.PENDING);
        pending.forEach(application -> application.cancelByHost(now));

        List<Participant> joined =
                participantRepository.findAllByMeetupIdAndStatus(meetupId, ParticipationStatus.JOINED);
        joined.forEach(participant -> participant.cancelByHost(now));

        meetup.cancel();
        // 기다리던 신청자와 참가자 모두에게 알린다 (B4). 같은 사람이 양쪽에 있을 수 있으므로
        // 중복 방지 값이 회원과 글로 만들어져 한 번만 간다
        notifyAll(meetup, pending, joined, receiver -> notifier.meetupCanceled(meetup, receiver, now));
        return new CancellationResult(meetup, pending.size(), joined.size());
    }

    /**
     * 기다리는 신청자와 참가 중인 사람 모두에게 알린다 (B4).
     *
     * <p>같은 사람이 양쪽에 있을 수 있다 — 신청했다가 승인된 뒤 또 신청한 경우다. 중복 방지 값이
     * {@code 종류:회원:글}이라 두 번 저장되지 않지만, 받을 사람을 한 번만 훑도록 여기서도 겹치지 않게 한다.
     */
    private void notifyAll(
            Meetup meetup,
            List<Application> pending,
            List<Participant> joined,
            java.util.function.Consumer<com.minton.match.member.domain.Member> notify) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (Application application : pending) {
            if (seen.add(application.memberId())) {
                notify.accept(application.member());
            }
        }
        for (Participant participant : joined) {
            if (seen.add(participant.memberId())) {
                notify.accept(participant.member());
            }
        }
    }

    private Meetup lockAsHost(Long hostId, Long meetupId) {
        Meetup meetup = meetupRepository
                .findByIdForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
        if (!meetup.isHostedBy(hostId)) {
            throw new BusinessException(MeetupErrorCode.NOT_HOST);
        }
        return meetup;
    }

    /** 시작 시각이 지난 글을 마감한다 (B6, D32). 돌아온 수는 이번에 마감한 글 수다. */
    @Transactional
    public int closeStartedMeetups() {
        return meetupRepository.closeStarted(clock.instant());
    }

    /** 찾기의 기본 기간. 날짜를 주지 않으면 오늘부터 60일 뒤까지다. */
    public LocalDate defaultFrom(LocalDate from) {
        return from == null ? Kst.today(clock.instant()) : from;
    }

    public LocalDate defaultTo(LocalDate to) {
        return to == null ? Kst.today(clock.instant()).plusDays(MeetupPolicy.MAX_DAYS_AHEAD) : to;
    }

    /**
     * 자리표가 가리키는 묶음이 지금 조건의 몇 번째인지.
     *
     * <p>맞는 묶음이 없으면 {@code 400 INVALID_CURSOR}다. 로그인하거나 로그아웃하면, 또는 `내 급수만`을 켜고 끄면
     * 묶음 구성이 달라진다. 그때 자리표를 그대로 쓰면 글을 건너뛰거나 같은 글이 두 번 나오므로, 조용히 넘기지 않고
     * 처음부터 다시 부르게 한다.
     */
    private int phaseIndex(List<Boolean> phases, MeetupCursor cursor) {
        for (int index = 0; index < phases.size(); index++) {
            if (java.util.Objects.equals(phases.get(index), cursor.forMe())) {
                return index;
            }
        }
        throw new BusinessException(
                MeetupErrorCode.INVALID_CURSOR, "자리표의 묶음이 지금 조건에 없음: " + cursor.forMe());
    }

    /**
     * 어떤 묶음을 차례로 가져올지.
     *
     * <p>급수가 있는 회원에게는 `내 급수로 갈 수 있는 글`과 `나머지`를 차례로, `내 급수만`을 고르면 앞 묶음만 본다. 비회원과 급수를 아직 넣지
     * 않은 회원에게는 가를 기준이 없으므로 한 묶음이다.
     */
    private List<Boolean> phases(MeetupSearchConditions conditions) {
        if (!conditions.viewer().hasSkillLevel()) {
            return java.util.Collections.singletonList(null);
        }
        return conditions.onlyForMe() ? List.of(Boolean.TRUE) : List.of(Boolean.TRUE, Boolean.FALSE);
    }

    /**
     * 다음 자리표. 한 쪽을 다 채우지 못했으면 더 볼 것이 없다는 뜻이라 {@code null}이다.
     *
     * <p>마지막으로 가져온 묶음을 그대로 담아야 다음 쪽이 그 묶음의 이어지는 자리부터 읽는다.
     */
    private String nextCursor(List<Meetup> items, int size, Boolean lastPhase) {
        if (items.size() < size) {
            return null;
        }
        Meetup last = items.getLast();
        return new MeetupCursor(lastPhase, last.startAt(), last.id()).encode();
    }

    private void addSlots(Meetup meetup, List<MeetupCreateCommand.SlotCommand> slots) {
        for (MeetupCreateCommand.SlotCommand slot : slots) {
            if (slot.minSkillLevel().order() > slot.maxSkillLevel().order()) {
                throw new BusinessException(
                        MeetupErrorCode.SLOT_RANGE_INVALID, slot.minSkillLevel() + "~" + slot.maxSkillLevel());
            }
            try {
                meetup.addSlot(slot.minSkillLevel(), slot.maxSkillLevel(), slot.capacity());
            } catch (IllegalArgumentException e) {
                throw new BusinessException(MeetupErrorCode.SLOT_RANGE_OVERLAPPED, e.getMessage());
            }
        }
    }

    private void addReservedMembers(Meetup meetup, List<MeetupCreateCommand.ReservedCommand> reserved) {
        if (reserved == null) {
            return;
        }
        for (MeetupCreateCommand.ReservedCommand each : reserved) {
            try {
                meetup.addReservedCount(each.skillLevel(), each.count());
            } catch (IllegalArgumentException e) {
                throw new BusinessException(CommonErrorCode.INVALID_REQUEST, e.getMessage());
            }
        }
    }

    private Set<MatchType> matchTypes(Set<MatchType> matchTypes) {
        return matchTypes == null || matchTypes.isEmpty()
                ? EnumSet.noneOf(MatchType.class)
                : EnumSet.copyOf(matchTypes);
    }

    private Area findArea(String code) {
        return Area.findByCode(code)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.AREA_NOT_FOUND, code));
    }

    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 이 급수가 들어갈 구간이 있는지. 상세 화면의 안내에 쓴다. */
    public boolean hasSlotFor(Meetup meetup, SkillLevel level) {
        return meetup.slotFor(level).isPresent();
    }

    /** 나눠 불러온 목록 한 쪽. */
    public record MeetupPage(List<Meetup> items, String nextCursor) {}

    /** 글을 취소한 결과. 몇 명에게 영향이 갔는지 함께 돌려준다. */
    public record CancellationResult(Meetup meetup, int canceledApplicationCount, int canceledParticipantCount) {}
}
