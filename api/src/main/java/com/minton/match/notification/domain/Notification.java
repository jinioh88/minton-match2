package com.minton.match.notification.domain;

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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * 보낼 알림 한 건 (S13, S14).
 *
 * <p><b>변경과 함께 저장하고 발송은 따로 한다</b>
 * ([01-overview.md](../../../../../../../../docs/architecture/01-overview.md)의 `알림`). 승인이나 수정 같은
 * 요청이 FCM을 기다리지 않게 하려는 것이다. 발송이 늦거나 실패해도 그 요청은 느려지지 않는다.
 *
 * <p><b>같은 알림이 두 번 가지 않는 근거는 셋이다.</b>
 *
 * <ol>
 *   <li>{@code dedupeKey}의 유니크 제약이 같은 행을 두 번 만들지 못하게 한다
 *   <li>조건부 갱신({@code claim})이 같은 행을 두 작업이 함께 집지 못하게 한다
 *   <li>{@code (알림, 기기)} 유니크 제약이 같은 기기에 두 번 보내지 못하게 한다
 *       ({@link NotificationDelivery})
 * </ol>
 *
 * <p>다만 <b>FCM이 받아들인 뒤 기록하기 전에 서버가 꺼지면</b> 회수할 때 그 기기에 한 번 더 간다. 두 가지를
 * 한 번에 끝내는 방법이 없어 없앨 수 없는 틈이다. <b>드물게 두 번 가는 쪽과 드물게 아예 안 가는 쪽 가운데
 * 앞을 골랐다</b> — 승인이나 취소를 모르고 지나가는 것이 한 번 더 보이는 것보다 나쁘다.
 */
@Entity
@Table(
        name = "notification",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_dedupe", columnNames = "dedupe_key"),
        indexes = @Index(name = "idx_notification_due", columnList = "status, send_after"))
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "member_id", nullable = false, insertable = false, updatable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    /** 누르면 열 화면. 같은 종류라도 받는 사람에 따라 다르다 (모임 전 안내). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationScreen screen;

    @Column(nullable = false, length = 100)
    private String title;

    /** 늘 `일시 · 동네`다 (G8). 닉네임과 한마디, 내보낸 이유는 넣지 않는다 — 잠금 화면에 보인다. */
    @Column(nullable = false, length = 200)
    private String body;

    @Column(name = "meetup_id", nullable = false)
    private Long meetupId;

    /** 승인·거절 알림에만 있다. */
    @Column(name = "application_id")
    private Long applicationId;

    /** 내보내기 알림에만 있다. */
    @Column(name = "participant_id")
    private Long participantId;

    /**
     * 중복 방지 값. {@code 종류:회원:관련 번호} 꼴이다.
     *
     * <p><b>비울 수 있다.</b> 보내지 않기로 한 알림이 다음 알림을 막으면 안 되기 때문이다. MySQL의 유니크
     * 제약은 {@code NULL}을 여럿 허용하므로, 기록은 남기고 막는 힘만 푼다.
     */
    @Column(name = "dedupe_key", length = 120)
    private String dedupeKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status;

    /** 이 시각이 지나야 보낸다. 조용한 시간(N7)에 만들어진 빈자리 알림은 다음 아침 8시다. */
    @Column(name = "send_after", nullable = false)
    private Instant sendAfter;

    @Column(nullable = false)
    private int attempts;

    /** 발송기가 집은 시각. 5분이 지나도 `보내는 중`이면 회수한다. */
    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "last_error", length = 200)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected Notification() {}

    private Notification(Builder builder) {
        this.member = builder.member;
        this.memberId = builder.member.id();
        this.type = builder.type;
        this.screen = builder.screen;
        this.title = builder.title;
        this.body = builder.body;
        this.meetupId = builder.meetupId;
        this.applicationId = builder.applicationId;
        this.participantId = builder.participantId;
        this.dedupeKey = builder.dedupeKey;
        this.status = NotificationStatus.PENDING;
        this.sendAfter = builder.sendAfter;
        this.createdAt = builder.now;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * 실제로 보내 보기로 했다. <b>밤에 미루거나 그만둔 것은 세지 않는다</b> — 그러면 아침에 남은 차례가 줄어
     * 세 번밖에 보내지 못한다 (2027-01-02에 공통 세션이 짚음).
     */
    public void countAttempt() {
        this.attempts++;
    }

    /** 보냈다. */
    public void markSent(Instant now) {
        this.status = NotificationStatus.SENT;
        this.sentAt = now;
        this.lastError = null;
    }

    /** 받을 기기가 없었다. */
    public void markNoDevice() {
        this.status = NotificationStatus.NO_DEVICE;
    }

    /**
     * 보내지 않기로 했다 (N7, N8).
     *
     * <p><b>중복 방지 값을 비운다.</b> 보내지 않은 알림이 다음 알림을 막으면 안 된다.
     */
    public void skip(String reason) {
        this.status = NotificationStatus.SKIPPED;
        this.dedupeKey = null;
        this.lastError = reason;
    }

    /** 보내지 못했다. 다시 해 볼 차례가 남았으면 {@code PENDING}으로 되돌리고 보낼 시각을 뒤로 민다. */
    public void markFailed(String error, Instant nextTry) {
        this.lastError = error == null ? null : error.substring(0, Math.min(error.length(), 200));
        if (nextTry == null) {
            this.status = NotificationStatus.FAILED;
            return;
        }
        this.status = NotificationStatus.PENDING;
        this.sendAfter = nextTry;
        this.claimedAt = null;
    }

    /** 조용한 시간에 걸려 보낼 시각을 미룬다 (N7). 보낼 때마다 다시 본다. */
    public void postponeTo(Instant sendAfter) {
        this.sendAfter = sendAfter;
        this.status = NotificationStatus.PENDING;
        this.claimedAt = null;
    }

    public Long id() {
        return id;
    }

    public Long memberId() {
        return memberId;
    }

    public Member member() {
        return member;
    }

    public NotificationType type() {
        return type;
    }

    public NotificationScreen screen() {
        return screen;
    }

    public String title() {
        return title;
    }

    public String body() {
        return body;
    }

    public Long meetupId() {
        return meetupId;
    }

    public Long applicationId() {
        return applicationId;
    }

    public Long participantId() {
        return participantId;
    }

    public String dedupeKey() {
        return dedupeKey;
    }

    public NotificationStatus status() {
        return status;
    }

    public Instant sendAfter() {
        return sendAfter;
    }

    public int attempts() {
        return attempts;
    }

    public Instant sentAt() {
        return sentAt;
    }

    /** 알림 하나를 만든다. 칸이 많아 빌더로 둔다. */
    public static final class Builder {

        private Member member;
        private NotificationType type;
        private NotificationScreen screen;
        private String title;
        private String body;
        private Long meetupId;
        private Long applicationId;
        private Long participantId;
        private String dedupeKey;
        private Instant sendAfter;
        private Instant now;

        private Builder() {}

        public Builder to(Member member) {
            this.member = member;
            return this;
        }

        public Builder type(NotificationType type) {
            this.type = type;
            return this;
        }

        public Builder screen(NotificationScreen screen) {
            this.screen = screen;
            return this;
        }

        public Builder text(String title, String body) {
            this.title = title;
            this.body = body;
            return this;
        }

        public Builder meetupId(Long meetupId) {
            this.meetupId = meetupId;
            return this;
        }

        public Builder applicationId(Long applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        public Builder participantId(Long participantId) {
            this.participantId = participantId;
            return this;
        }

        public Builder dedupeKey(String dedupeKey) {
            this.dedupeKey = dedupeKey;
            return this;
        }

        /** 만든 시각과, 이 시각이 지나야 보낸다는 시각. 같으면 바로 보낸다. */
        public Builder at(Instant now, Instant sendAfter) {
            this.now = now;
            this.sendAfter = sendAfter;
            return this;
        }

        public Notification build() {
            return new Notification(this);
        }
    }
}
