package com.minton.match.meetup.domain;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.domain.Member;
import jakarta.persistence.Column;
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

    private void end(ParticipationStatus next, Instant now) {
        if (!status.isJoined()) {
            throw new IllegalStateException("참가 중이 아니다: " + status);
        }
        this.status = next;
        this.endedAt = now;
    }

    /** 시작 24시간 전부터면 늦은 취소다 (P4). */
    private boolean isLateCancellation(Instant now) {
        return !now.isBefore(lateCancellationFrom());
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
}
