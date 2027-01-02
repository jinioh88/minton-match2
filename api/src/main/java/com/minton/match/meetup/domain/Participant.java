package com.minton.match.meetup.domain;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/**
 * 승인되어 참가 중인 사람 (S08, S10).
 *
 * <p>급수는 <b>신청할 때의 급수</b>를 그대로 옮긴다(D51). 구간이 그 급수로 정해졌으므로, 나중에 급수를 바꿔도 급수 구성(B9)과 구간이 어긋나지
 * 않아야 한다.
 *
 * <p>주최자는 참가자가 아니다. 정원에 넣지 않고(B1) 역할도 {@code HOST}만 가진다(D55).
 */
@Entity
@Table(
        name = "participant",
        indexes = {
            @Index(name = "idx_participant_slot", columnList = "slot_id, status"),
            @Index(name = "idx_participant_meetup", columnList = "meetup_id, status"),
            @Index(name = "idx_participant_member", columnList = "member_id, status")
        })
public class Participant {

    /** 이 시간 안에 취소하면 늦은 취소로 기록한다 (P4). */
    public static final Duration LATE_CANCELLATION_WINDOW = Duration.ofHours(24);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meetup_id", nullable = false)
    private Meetup meetup;

    @Column(name = "meetup_id", nullable = false, insertable = false, updatable = false)
    private Long meetupId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false)
    private MeetupSlot slot;

    @Column(name = "slot_id", nullable = false, insertable = false, updatable = false)
    private Long slotId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "member_id", nullable = false, insertable = false, updatable = false)
    private Long memberId;

    /** 참가할 때의 급수. 신청할 때의 급수와 같다. */
    @Enumerated(EnumType.STRING)
    @Column(name = "skill_level", nullable = false, length = 10)
    private SkillLevel skillLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ParticipationRoute route;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ParticipationStatus status;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    /** 시작 24시간 전부터의 취소였는지 (P4). 신청은 제한하지 않고 기록만 남긴다. */
    @Column(name = "late_cancellation", nullable = false)
    private boolean lateCancellation;

    /**
     * 주최자가 고른 내보낸 이유 (C11, N4). 내보낸 참가에만 있다.
     *
     * <p><b>내보내진 본인에게도 보여준다.</b> 주최자가 보는 참가자 목록과 본인의 `내 참가`에 같은 값이 들어간다 (web R9 ③).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "removal_reason", length = 20)
    private RemovalReason removalReason;

    /**
     * <b>신청할 때의</b> 일시·동네·장소·참가비 (N10).
     *
     * <p>승인할 때가 아니라 신청할 때의 값이다. 늦은 취소 예외는 "바뀌기 전에 신청한 사람 모두"에게 적용되고,
     * 기다리던 신청이 바뀐 뒤에 승인됐어도 같기 때문이다.
     */
    @Embedded
    private MeetupSnapshot appliedSnapshot;

    protected Participant() {}

    private Participant(Application application, Instant now) {
        this.meetup = application.meetup();
        this.meetupId = application.meetupId();
        this.slot = application.slot();
        this.slotId = application.slot().id();
        this.member = application.member();
        this.memberId = application.memberId();
        this.skillLevel = application.appliedSkillLevel();
        this.route = ParticipationRoute.APPLICATION;
        this.status = ParticipationStatus.JOINED;
        this.joinedAt = now;
        this.appliedSnapshot = application.appliedSnapshot() == null
                ? null
                : MeetupSnapshot.copyOf(application.appliedSnapshot());
    }

    /** 승인된 신청에서 참가 기록을 만든다. */
    public static Participant fromApproved(Application application, Instant now) {
        return new Participant(application, now);
    }

    /**
     * 본인이 취소한다 (S10). 자리가 다시 열린다.
     *
     * @return 늦은 취소였는지 (P4)
     */
    public boolean cancel(Instant now) {
        end(ParticipationStatus.CANCELED, now);
        this.lateCancellation = isLateCancellation(now);
        return lateCancellation;
    }

    /**
     * 주최자가 글을 취소했다 (D41).
     *
     * <p><b>늦은 취소로 기록하지 않는다.</b> 참가자가 취소한 것이 아니다.
     */
    public void cancelByHost(Instant now) {
        end(ParticipationStatus.CANCELED_BY_HOST, now);
    }

    /**
     * 주최자가 이 사람을 내보냈다 (C11, N4, N5).
     *
     * <p><b>늦은 취소로도 노쇼로도 기록하지 않는다.</b> 본인이 취소한 것이 아니다(C11). 자리는 다시 열리고, 내보내진 사람은 그 글에
     * 다시 신청할 수 없다(N5).
     */
    public void removeByHost(RemovalReason reason, Instant now) {
        end(ParticipationStatus.REMOVED_BY_HOST, now);
        this.removalReason = reason;
    }

    private void end(ParticipationStatus next, Instant now) {
        if (!status.isJoined()) {
            throw new IllegalStateException("참가 중이 아니다: " + status);
        }
        this.status = next;
        this.endedAt = now;
    }

    /**
     * 시작 24시간 전부터면 늦은 취소다 (P4).
     *
     * <p><b>일시나 장소가 신청한 뒤에 바뀐 모임은 예외다</b>(N3, N10). 내가 신청한 모임과 달라졌으므로 언제 취소해도
     * 늦은 취소로 남기지 않는다.
     */
    private boolean isLateCancellation(Instant now) {
        return !lateCancellationExempt() && !now.isBefore(lateCancellationFrom());
    }

    /** 이 시각부터 취소하면 늦은 취소로 기록된다. 화면이 미리 안내하는 데 쓴다 (D48). */
    public Instant lateCancellationFrom() {
        return meetup.startAt().minus(LATE_CANCELLATION_WINDOW);
    }

    public Long id() {
        return id;
    }

    public Long meetupId() {
        return meetupId;
    }

    public Meetup meetup() {
        return meetup;
    }

    public MeetupSlot slot() {
        return slot;
    }

    public Long slotId() {
        return slotId;
    }

    public Member member() {
        return member;
    }

    public Long memberId() {
        return memberId;
    }

    public SkillLevel skillLevel() {
        return skillLevel;
    }

    public ParticipationRoute route() {
        return route;
    }

    public ParticipationStatus status() {
        return status;
    }

    public Instant joinedAt() {
        return joinedAt;
    }

    public Instant endedAt() {
        return endedAt;
    }

    public boolean lateCancellation() {
        return lateCancellation;
    }

    /** 내보낸 이유. 내보낸 참가가 아니면 {@code null}이다. */
    public RemovalReason removalReason() {
        return removalReason;
    }

    /**
     * 일시나 장소가 신청한 뒤에 바뀌어 <b>늦은 취소로 기록하지 않는지</b> (N3, N10, N15).
     *
     * <p>참가비만 바뀐 것은 해당하지 않고, 원래대로 돌아오면 다시 거짓이다.
     */
    public boolean lateCancellationExempt() {
        return appliedSnapshot != null && appliedSnapshot.exemptsLateCancellation(meetup);
    }

    public MeetupSnapshot appliedSnapshot() {
        return appliedSnapshot;
    }
}
