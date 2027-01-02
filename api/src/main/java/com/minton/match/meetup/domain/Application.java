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
import java.time.Instant;

/**
 * 모집 글에 낸 신청 (S07).
 *
 * <p>구간은 신청할 때의 급수로 서버가 정한다(D36). <b>신청한 뒤 급수를 바꿔도 구간과 신청 당시 급수는 그대로다</b>(D51). 승인하면 이 급수가 참가
 * 기록과 급수 구성(B9)에 들어간다.
 *
 * <p>한 글에 유효한 신청은 회원당 하나다. 부분 유니크 인덱스는 MySQL에 없고 {@code ddl-auto}로도 만들 수 없으므로 글 행을 잠근 뒤
 * 애플리케이션에서 막는다.
 */
@Entity
@Table(
        name = "application",
        indexes = {
            @Index(name = "idx_application_meetup", columnList = "meetup_id, status"),
            @Index(name = "idx_application_member", columnList = "member_id, status")
        })
public class Application {

    /** 한마디의 최대 길이 (C1). */
    public static final int MAX_MESSAGE_LENGTH = 200;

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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "member_id", nullable = false, insertable = false, updatable = false)
    private Long memberId;

    /** 신청할 때의 급수. 구간은 이 급수로 정해졌다. */
    @Enumerated(EnumType.STRING)
    @Column(name = "applied_skill_level", nullable = false, length = 10)
    private SkillLevel appliedSkillLevel;

    @Column(length = MAX_MESSAGE_LENGTH)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @Column(name = "applied_at", nullable = false)
    private Instant appliedAt;

    /** 승인하거나 거절한 시각. 기다리는 중이면 비어 있다. */
    @Column(name = "decided_at")
    private Instant decidedAt;

    /**
     * 신청할 때의 일시·동네·장소·참가비 (app R10 ①).
     *
     * <p>화면이 `신청한 뒤 바뀌었어요`를 보여주고 늦은 취소 예외(N3, N10)를 가리는 데 쓴다.
     * 2027-W02 전에 만들어진 신청에는 없을 수 있어 칸을 비울 수 있게 둔다.
     */
    @Embedded
    private MeetupSnapshot appliedSnapshot;

    protected Application() {}

    private Application(Meetup meetup, MeetupSlot slot, Member member, String message, Instant now) {
        this.meetup = meetup;
        this.meetupId = meetup.id();
        this.slot = slot;
        this.member = member;
        this.memberId = member.id();
        this.appliedSkillLevel = member.skillLevel();
        this.message = message;
        this.status = ApplicationStatus.PENDING;
        this.appliedAt = now;
        this.appliedSnapshot = MeetupSnapshot.of(meetup);
    }

    public static Application apply(Meetup meetup, MeetupSlot slot, Member member, String message, Instant now) {
        return new Application(meetup, slot, member, message, now);
    }

    /** 승인한다. 기다리는 신청만 승인할 수 있다. */
    public void approve(Instant now) {
        changeDecided(ApplicationStatus.APPROVED, now);
    }

    public void reject(Instant now) {
        changeDecided(ApplicationStatus.REJECTED, now);
    }

    /** 본인이 승인 전에 취소한다. */
    public void cancel(Instant now) {
        changeDecided(ApplicationStatus.CANCELED, now);
    }

    /** 주최자가 처리하지 않은 채 시작 시각이 지났다 (D37). */
    public void expire(Instant now) {
        changeDecided(ApplicationStatus.EXPIRED, now);
    }

    /** 주최자가 글을 취소했다 (D41). 승인된 신청은 그대로 두고 기다리는 신청만 바꾼다. */
    public void cancelByHost(Instant now) {
        changeDecided(ApplicationStatus.CANCELED_BY_HOST, now);
    }

    private void changeDecided(ApplicationStatus next, Instant now) {
        if (!status.isPending()) {
            throw new IllegalStateException("기다리는 신청이 아니다: " + status);
        }
        this.status = next;
        this.decidedAt = now;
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

    public Member member() {
        return member;
    }

    public Long memberId() {
        return memberId;
    }

    public SkillLevel appliedSkillLevel() {
        return appliedSkillLevel;
    }

    public String message() {
        return message;
    }

    public ApplicationStatus status() {
        return status;
    }

    public Instant appliedAt() {
        return appliedAt;
    }

    public Instant decidedAt() {
        return decidedAt;
    }

    /** 신청할 때의 일시·동네·장소·참가비. 2027-W02 전의 신청에는 없을 수 있다 */
    public MeetupSnapshot appliedSnapshot() {
        return appliedSnapshot;
    }
}
