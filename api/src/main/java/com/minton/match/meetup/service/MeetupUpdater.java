package com.minton.match.meetup.service;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.reference.Area;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupChangedField;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.domain.ReservedCount;
import com.minton.match.meetup.error.MeetupDuplicatedException;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.error.MeetupVersionMismatchException;
import com.minton.match.meetup.repository.ApplicationRepository;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 모집 글을 고친다 (S11의 나머지, N1·N2).
 *
 * <p>{@link MeetupService}에서 뺀 이유는 길이 때문이다. 확인할 것이 많다 — 언제까지 고칠 수 있는지(N1), 기다리는 신청자와 참가자가
 * 벗어나지 않는지(N2), 같은 내용을 다시 저장한 것인지, 그사이 다른 기기가 먼저 고쳤는지.
 *
 * <p><b>트랜잭션은 부르는 쪽({@link MeetupService#update})이 연다.</b> 모집 글 행을 잠그는 조회가 트랜잭션의 첫 조회여야 하기
 * 때문이다(ADR 0004). 여기서는 이미 잠긴 글을 받아 고치기만 한다.
 */
@Component
public class MeetupUpdater {

    private final MeetupRepository meetupRepository;
    private final ApplicationRepository applicationRepository;
    private final ParticipantRepository participantRepository;
    private final MeetupPolicy policy;

    public MeetupUpdater(
            MeetupRepository meetupRepository,
            ApplicationRepository applicationRepository,
            ParticipantRepository participantRepository,
            MeetupPolicy policy) {
        this.meetupRepository = meetupRepository;
        this.applicationRepository = applicationRepository;
        this.participantRepository = participantRepository;
        this.policy = policy;
    }

    /**
     * 잠긴 글을 고친다.
     *
     * @param meetup 모집 글 행을 잠그고 읽어 온 글
     */
    public MeetupUpdateResult update(Meetup meetup, MeetupUpdateCommand command, Instant now) {
        checkEditable(meetup, now);

        Target target = resolve(meetup, command, now);

        boolean staleVersion = command.version() != meetup.version();
        if (staleVersion) {
            // 판이 다르면 "같은 내용인지"를 먼저 본다. 답을 놓치고 다시 보낸 요청이 여기서 걸린다 (web R9 ⑤).
            if (target.sameAsNow(meetup)) {
                return MeetupUpdateResult.unchanged(meetup);
            }
            // 그사이 지워진 구간을 보냈을 수 있다. 화면에 필요한 것은 지금 글이므로 `없는 구간`이 아니라
            // 판 어긋남으로 답한다 (2027-01-01에 공통 세션이 찾음)
            throw new MeetupVersionMismatchException(meetup.id(), command.version(), meetup.version());
        }
        // 판이 맞는데 없는 번호를 보낸 것은 부르는 쪽의 잘못이다. 내용이 우연히 지금과 같더라도 알려준다
        target.unknownSlotIds().stream().findFirst().ifPresent(slotId -> {
            throw new BusinessException(MeetupErrorCode.SLOT_NOT_FOUND, String.valueOf(slotId));
        });
        if (target.sameAsNow(meetup)) {
            return MeetupUpdateResult.unchanged(meetup);
        }

        checkDuplicated(meetup, target);
        List<Application> pending =
                applicationRepository.findAllByMeetupIdAndStatus(meetup.id(), ApplicationStatus.PENDING);
        List<Participant> joined =
                participantRepository.findAllByMeetupIdAndStatus(meetup.id(), ParticipationStatus.JOINED);
        checkGenderCondition(target, pending, joined);
        checkSlots(meetup, target, pending, joined);

        // 알릴 항목은 고치기 전에 뽑는다. 고친 뒤에는 글이 이미 새 값이라 아무것도 바뀌지 않은 것으로 보인다.
        Set<MeetupChangedField> notifiable = target.changedNotifiableFields(meetup);

        apply(meetup, target, joined);
        meetup.bumpVersion();
        return MeetupUpdateResult.changed(meetup, notifiable, command.touchesSeatConditions());
    }

    /** N1: 시작 전까지만, 취소한 글은 안 된다. 마감한 글은 고칠 수 있고 {@code OPEN}으로 돌아가지 않는다. */
    private void checkEditable(Meetup meetup, Instant now) {
        if (meetup.status() == MeetupStatus.CANCELED) {
            throw new BusinessException(MeetupErrorCode.MEETUP_CANCELED);
        }
        if (meetup.hasStarted(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_ALREADY_STARTED);
        }
    }

    /** 보낸 항목을 지금 값과 합쳐 "고친 뒤의 모습"을 만든다. 값 자체의 규칙(일시, 장소)도 여기서 본다. */
    private Target resolve(Meetup meetup, MeetupUpdateCommand command, Instant now) {
        Instant startAt = command.startAt() == null ? meetup.startAt() : command.startAt();
        Instant endAt = command.endAt() == null ? meetup.endAt() : command.endAt();
        if (command.startAt() != null || command.endAt() != null) {
            policy.checkSchedule(startAt, endAt, now);
        }

        Area area = command.areaCode() == null ? meetup.area() : findArea(command.areaCode());
        String placeName =
                command.placeName() == null ? meetup.placeName() : policy.checkPlaceName(command.placeName());

        ResolvedSlots slots = resolveSlots(meetup, command);
        return new Target(
                command.type() == null ? meetup.type() : command.type(),
                startAt,
                endAt,
                area,
                placeName,
                slots.slots(),
                slots.unknownSlotIds(),
                command.reservedMembers(),
                command.genderCondition() == null ? meetup.genderCondition() : command.genderCondition(),
                command.matchTypes() == null ? meetup.matchTypes() : normalize(command.matchTypes()),
                command.feeWon() == null ? meetup.feeWon() : command.feeWon().value(),
                command.description() == null
                        ? meetup.description()
                        : normalizeDescription(command.description().value()));
    }

    /**
     * 구간을 번호로 짝지어 "고친 뒤의 구간 목록"을 만든다 (D57).
     *
     * <p>{@code slots}를 보내지 않으면 지금 구간을 그대로 쓴다. 보내면 그 목록이 전체를 대신한다 — 번호가 있으면 그 구간을 고치고, 없으면
     * 새 구간이고, 목록에 없는 기존 구간은 없앤다.
     */
    private ResolvedSlots resolveSlots(Meetup meetup, MeetupUpdateCommand command) {
        if (command.slots() == null) {
            return new ResolvedSlots(
                    meetup.slots().stream()
                            .map(slot ->
                                    new TargetSlot(slot, slot.minSkillLevel(), slot.maxSkillLevel(), slot.capacity()))
                            .toList(),
                    List.of());
        }
        List<TargetSlot> targets = new ArrayList<>();
        List<Long> unknown = new ArrayList<>();
        for (MeetupUpdateCommand.SlotCommand each : command.slots()) {
            if (each.minSkillLevel().order() > each.maxSkillLevel().order()) {
                throw new BusinessException(
                        MeetupErrorCode.SLOT_RANGE_INVALID, each.minSkillLevel() + "~" + each.maxSkillLevel());
            }
            MeetupSlot existing = each.slotId() == null ? null : findSlot(meetup, each.slotId());
            if (each.slotId() != null && existing == null) {
                unknown.add(each.slotId());
            }
            targets.add(new TargetSlot(existing, each.minSkillLevel(), each.maxSkillLevel(), each.capacity()));
        }
        checkNoOverlap(targets);
        return new ResolvedSlots(targets, unknown);
    }

    /**
     * 번호로 구간을 찾는다. <b>없으면 여기서 던지지 않고 {@code null}을 돌려준다.</b>
     *
     * <p>판을 견주기 전에 던지면, 그사이 다른 기기가 지운 구간을 보낸 요청에 {@code 400 SLOT_NOT_FOUND}가
     * 나간다. 그때 화면에 필요한 것은 지금 글이므로 판 어긋남으로 답해야 한다. 어떤 답을 줄지는
     * {@link #update}가 판을 본 뒤에 고른다.
     *
     * <p>감춘 구간은 찾지 않는다. 이미 없앤 구간을 다시 고칠 수는 없다.
     */
    private MeetupSlot findSlot(Meetup meetup, Long slotId) {
        return meetup.slots().stream()
                .filter(slot -> slotId.equals(slot.id()))
                .findFirst()
                .orElse(null);
    }

    /** 고친 뒤의 구간 목록과, 번호를 보냈지만 찾지 못한 것들. */
    private record ResolvedSlots(List<TargetSlot> slots, List<Long> unknownSlotIds) {}

    private void checkNoOverlap(List<TargetSlot> targets) {
        for (int i = 0; i < targets.size(); i++) {
            for (int j = i + 1; j < targets.size(); j++) {
                if (targets.get(i).overlaps(targets.get(j))) {
                    throw new BusinessException(
                            MeetupErrorCode.SLOT_RANGE_OVERLAPPED,
                            targets.get(i).label() + ", " + targets.get(j).label());
                }
            }
        }
    }

    /** 같은 시각·동네·장소에 내 다른 글이 있으면 안 된다 (D35). 자기 자신은 빼고 본다. */
    private void checkDuplicated(Meetup meetup, Target target) {
        if (meetup.status() != MeetupStatus.OPEN) {
            // 모집 중인 글만 중복으로 본다. 마감한 글은 새 신청을 받지 않으므로 겹쳐도 헷갈리지 않는다
            return;
        }
        meetupRepository
                .findFirstByHostIdAndStatusAndStartAtAndAreaAndPlaceName(
                        meetup.hostId(), MeetupStatus.OPEN, target.startAt(), target.area(), target.placeName())
                .filter(found -> !found.id().equals(meetup.id()))
                .ifPresent(found -> {
                    throw new MeetupDuplicatedException(found.id());
                });
    }

    /**
     * N2: 성별 조건을 좁혀 기다리는 신청자나 참가자가 벗어나면 막는다.
     *
     * <p>성별은 회원에게 있어 한 명씩 읽는다. <b>조건이 {@code ANY}가 아니면 바꾸지 않았어도 읽는다</b> —
     * 조건이 그대로여도 신청자가 벗어나 있을 수는 없으므로 헛일이지만, "바뀌었는지"를 따로 들고 다니는 것보다
     * 단순하다. 성별 조건이 있는 글에서 수정할 때만 몇 줄 더 읽는다.
     */
    private void checkGenderCondition(Target target, List<Application> pending, List<Participant> joined) {
        GenderCondition condition = target.genderCondition();
        if (condition == GenderCondition.ANY) {
            return;
        }
        Gender required = condition == GenderCondition.MALE_ONLY ? Gender.MALE : Gender.FEMALE;
        boolean excluded = pending.stream().anyMatch(each -> each.member().gender() != required)
                || joined.stream().anyMatch(each -> each.member().gender() != required);
        if (excluded) {
            throw new BusinessException(
                    MeetupErrorCode.GENDER_CONDITION_EXCLUDES_MEMBERS, "성별 조건을 좁힘: " + condition);
        }
    }

    /** N2: 사람이 달린 구간을 없애거나, 범위를 좁혀 벗어나게 하거나, 승인한 수보다 적게 줄이는 것을 막는다. */
    private void checkSlots(Meetup meetup, Target target, List<Application> pending, List<Participant> joined) {
        for (MeetupSlot slot : meetup.slots()) {
            boolean kept = target.slots().stream().anyMatch(each -> each.isFor(slot));
            if (kept) {
                continue;
            }
            blockIfOccupied(slot, pending, joined, MeetupErrorCode.SLOT_IN_USE, "뺄");
        }

        for (TargetSlot target0 : target.slots()) {
            MeetupSlot slot = target0.existing();
            if (slot == null) {
                continue;
            }
            long joinedHere =
                    joined.stream().filter(each -> slot.id().equals(each.slotId())).count();
            if (target0.capacity() < joinedHere) {
                throw BusinessException.withMessage(
                        MeetupErrorCode.SLOT_CAPACITY_BELOW_TAKEN,
                        "이미 " + joinedHere + "명을 승인해 " + joinedHere + "명보다 줄일 수 없어요",
                        "정원 " + target0.capacity() + " < 승인 " + joinedHere);
            }
            checkStillCovered(slot, target0, pending, joined);
        }
    }

    /** 구간에 기다리는 신청자나 참가자가 있으면 막는다. 문구에 실제 급수를 채운다 (app R10 ⑤). */
    private void blockIfOccupied(
            MeetupSlot slot,
            List<Application> pending,
            List<Participant> joined,
            MeetupErrorCode code,
            String verb) {
        joined.stream()
                .filter(each -> slot.id().equals(each.slotId()))
                .findFirst()
                .ifPresent(each -> {
                    throw BusinessException.withMessage(
                            code,
                            "참가자 가운데 " + each.skillLevel().label() + " 급수가 있어 이 구간을 " + verb + " 수 없어요",
                            "구간 " + slot.id() + "에 참가자 있음");
                });
        pending.stream()
                .filter(each -> slot.id().equals(each.slot().id()))
                .findFirst()
                .ifPresent(each -> {
                    throw BusinessException.withMessage(
                            code,
                            "기다리는 신청자 가운데 " + each.appliedSkillLevel().label()
                                    + " 급수가 있어요. 신청을 먼저 처리해 주세요",
                            "구간 " + slot.id() + "에 기다리는 신청 있음");
                });
    }

    /**
     * 범위를 좁혔을 때 그 구간의 사람들이 여전히 드는지. 급수는 <b>신청할 때의 급수</b>로 본다 (D51).
     *
     * <p>문구에 채우는 급수는 <b>실제로 벗어난 사람</b>의 급수여야 한다. 그 구간의 아무나 집으면 아직 드는 사람의 급수가 나와,
     * 주최자가 멀쩡한 급수를 보고 무엇이 잘못됐는지 알 수 없다.
     */
    private void checkStillCovered(
            MeetupSlot slot, TargetSlot target, List<Application> pending, List<Participant> joined) {
        List<Participant> outJoined = joined.stream()
                .filter(each -> slot.id().equals(each.slotId()))
                .filter(each -> !target.covers(each.skillLevel()))
                .toList();
        List<Application> outPending = pending.stream()
                .filter(each -> slot.id().equals(each.slot().id()))
                .filter(each -> !target.covers(each.appliedSkillLevel()))
                .toList();
        blockIfOccupied(slot, outPending, outJoined, MeetupErrorCode.SLOT_RANGE_EXCLUDES_MEMBERS, "좁힐");
    }

    private void apply(Meetup meetup, Target target, List<Participant> joined) {
        meetup.changeType(target.type());
        meetup.changeSchedule(target.startAt(), target.endAt());
        meetup.changePlace(target.area(), target.placeName());
        meetup.changeGenderCondition(target.genderCondition());
        meetup.changeMatchTypes(target.matchTypes());
        meetup.changeFeeWon(target.feeWon());
        meetup.changeDescription(target.description());
        applySlots(meetup, target, joined);
        applyReservedMembers(meetup, target);
    }

    /**
     * 구간을 없애고, 고치고, 더한다. <b>순서가 중요하다.</b>
     *
     * <p>없애기 → 고치기 → 더하기 차례로 한다. 목록에 온 차례대로 처리하면, <b>기존 구간을 아직 좁히기 전에</b>
     * 새 구간이 들어와 {@code addSlot}의 겹침 검사에 걸린다. 구간 하나를 둘로 쪼개는 수정이 그렇다 —
     * {@code B~A} 하나를 {@code A~A}와 {@code B~B}로 나누면서 새 {@code A~A}가 먼저 오면, 그때 기존 구간은
     * 아직 {@code B~A}라서 겹친다. 화면이 높은 급수를 먼저 보여주므로 실제로 나오기 쉬운 차례다
     * (2027-01-01에 공통 세션이 찾음).
     *
     * <p>고친 뒤의 모습이 서로 겹치지 않는 것은 {@link #checkNoOverlap}이 이미 봤으므로, 차례만 맞추면 된다.
     *
     * <p><b>차 있던 구간의 정원을 늘리면 자리 세대를 올린다</b> (N13). 그래야 전에 빈자리 알림을 받았던
     * 사람에게 다시 간다. 원래 자리가 남아 있던 구간은 올리지 않는다 — 같은 자리를 두 번 알리게 된다.
     */
    private void applySlots(Meetup meetup, Target target, List<Participant> joined) {
        for (MeetupSlot slot : meetup.slots()) {
            boolean kept = target.slots().stream().anyMatch(each -> each.isFor(slot));
            if (!kept) {
                meetup.removeSlot(slot, isReferenced(slot));
            }
        }
        for (TargetSlot each : target.slots()) {
            if (each.existing() != null) {
                MeetupSlot slot = each.existing();
                long joinedHere =
                        joined.stream().filter(one -> slot.id().equals(one.slotId())).count();
                if (slot.capacity() <= joinedHere && each.capacity() > joinedHere) {
                    slot.markReopened();
                }
                meetup.changeSlot(slot, each.minSkillLevel(), each.maxSkillLevel(), each.capacity());
            }
        }
        for (TargetSlot each : target.slots()) {
            if (each.existing() == null) {
                meetup.addSlot(each.minSkillLevel(), each.maxSkillLevel(), each.capacity());
            }
        }
    }

    /** 지난 기록이 이 구간을 가리키고 있으면 행을 지우지 않고 감춰야 한다 (D57). */
    private boolean isReferenced(MeetupSlot slot) {
        return applicationRepository.existsBySlotId(slot.id())
                || participantRepository.existsBySlotId(slot.id());
    }

    private void applyReservedMembers(Meetup meetup, Target target) {
        if (target.reservedMembers() == null) {
            return;
        }
        Set<SkillLevel> seen = EnumSet.noneOf(SkillLevel.class);
        List<ReservedCount> replacements = new ArrayList<>();
        for (MeetupUpdateCommand.ReservedCommand each : target.reservedMembers()) {
            if (!seen.add(each.skillLevel())) {
                throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "같은 급수를 두 번 넣음: " + each.skillLevel());
            }
            replacements.add(meetup.newReservedCount(each.skillLevel(), each.count()));
        }
        meetup.replaceReservedCounts(replacements);
    }

    private Area findArea(String code) {
        return Area.findByCode(code).orElseThrow(() -> new BusinessException(CommonErrorCode.AREA_NOT_FOUND, code));
    }

    private Set<MatchType> normalize(Set<MatchType> matchTypes) {
        return matchTypes.isEmpty() ? EnumSet.noneOf(MatchType.class) : EnumSet.copyOf(matchTypes);
    }

    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 고친 뒤의 모습. 검증과 "같은 내용인지" 보기를 여기에 모은다. */
    private record Target(
            com.minton.match.meetup.domain.MeetupType type,
            Instant startAt,
            Instant endAt,
            Area area,
            String placeName,
            List<TargetSlot> slots,
            List<Long> unknownSlotIds,
            List<MeetupUpdateCommand.ReservedCommand> reservedMembers,
            GenderCondition genderCondition,
            Set<MatchType> matchTypes,
            Integer feeWon,
            String description) {

        /**
         * 지금 글과 모든 값이 같은지.
         *
         * <p><b>구간은 {@code slotId}를 빼고 급수 범위와 인원만 견준다</b> (app R13 ③). 구간을 새로 더한 수정의 답을 놓치면
         * 다시 보내는 구간에 번호가 없는데 서버에는 이미 생겨 있다. 번호까지 견주면 같은 내용인데도 충돌로 답하게 된다.
         * 구간은 서로 겹칠 수 없어 급수 범위가 같은 구간은 하나뿐이므로, 번호를 빼고 견주어도 엉뚱하게 짝지어지지 않는다.
         */
        boolean sameAsNow(Meetup meetup) {
            return type == meetup.type()
                    && startAt.equals(meetup.startAt())
                    && endAt.equals(meetup.endAt())
                    && area == meetup.area()
                    && placeName.equals(meetup.placeName())
                    && genderCondition == meetup.genderCondition()
                    && matchTypes.equals(meetup.matchTypes())
                    && Objects.equals(feeWon, meetup.feeWon())
                    && Objects.equals(description, meetup.description())
                    && sameSlotsAs(meetup)
                    && sameReservedAs(meetup);
        }

        private boolean sameSlotsAs(Meetup meetup) {
            List<MeetupSlot> current = meetup.slots();
            if (current.size() != slots.size()) {
                return false;
            }
            return slots.stream()
                    .allMatch(target -> current.stream()
                            .anyMatch(slot ->
                                    slot.sameShapeAs(target.minSkillLevel(), target.maxSkillLevel(), target.capacity())));
        }

        private boolean sameReservedAs(Meetup meetup) {
            if (reservedMembers == null) {
                return true;
            }
            List<ReservedCount> current = meetup.reservedCounts();
            if (current.size() != reservedMembers.size()) {
                return false;
            }
            return reservedMembers.stream()
                    .allMatch(target -> current.stream()
                            .anyMatch(each -> each.skillLevel() == target.skillLevel()
                                    && each.headCount() == target.count()));
        }

        /** 신청자와 참가자에게 알려야 하는 항목 가운데 실제로 바뀐 것 (B4). */
        Set<MeetupChangedField> changedNotifiableFields(Meetup meetup) {
            Set<MeetupChangedField> changed = new LinkedHashSet<>();
            if (!startAt.equals(meetup.startAt())) {
                changed.add(MeetupChangedField.START_AT);
            }
            if (!endAt.equals(meetup.endAt())) {
                changed.add(MeetupChangedField.END_AT);
            }
            if (area != meetup.area()) {
                changed.add(MeetupChangedField.AREA);
            }
            if (!placeName.equals(meetup.placeName())) {
                changed.add(MeetupChangedField.PLACE_NAME);
            }
            return changed;
        }

    }

    /** 고친 뒤의 구간 하나. {@code existing}이 {@code null}이면 새 구간이다. */
    private record TargetSlot(
            MeetupSlot existing, SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {

        boolean isFor(MeetupSlot slot) {
            return existing != null && existing.id().equals(slot.id());
        }

        boolean covers(SkillLevel level) {
            return level != null && level.isAtLeast(minSkillLevel) && level.isAtMost(maxSkillLevel);
        }

        boolean overlaps(TargetSlot other) {
            return minSkillLevel.order() <= other.maxSkillLevel.order()
                    && other.minSkillLevel.order() <= maxSkillLevel.order();
        }

        String label() {
            return minSkillLevel == maxSkillLevel
                    ? minSkillLevel.label()
                    : maxSkillLevel.label() + "~" + minSkillLevel.label();
        }
    }
}
