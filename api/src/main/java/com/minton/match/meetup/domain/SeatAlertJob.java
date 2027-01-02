package com.minton.match.meetup.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * 빈자리가 생겼다는 표시 (S14, N11).
 *
 * <p><b>받을 사람을 여기서 고르지 않는다.</b> 빈자리 알림은 다른 알림과 달리 <b>회원 전체를 훑어야</b>
 * 하는데, 자리를 연 쓰기(참가 취소, 내보내기, 글 수정)는 모집 글 행을 잠그고 있다. 그 안에서 수백 명을
 * 고르면 그만큼 글을 오래 쥐고 승인이 뒤에 줄을 선다.
 *
 * <p>그래서 자리가 열린 쓰기는 <b>이 행 하나만</b> 같은 트랜잭션에서 만들고, 별도 작업이 집어서 받을 사람을
 * 고른다. 나머지 알림은 받을 사람이 그 글의 신청자와 참가자뿐이라 같이 만든다.
 *
 * <p>같은 글에 여러 번 생겨도 괜찮다. 중복 방지 값(N13)이 같은 사람에게 두 번 가지 않게 한다.
 */
@Entity
@Table(
        name = "seat_alert_job",
        indexes = @Index(name = "idx_seat_alert_job_todo", columnList = "processed_at, id"))
public class SeatAlertJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "meetup_id", nullable = false)
    private Long meetupId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 처리한 시각. 아직이면 비어 있다. */
    @Column(name = "processed_at")
    private Instant processedAt;

    protected SeatAlertJob() {}

    private SeatAlertJob(Long meetupId, Instant createdAt) {
        this.meetupId = meetupId;
        this.createdAt = createdAt;
    }

    public static SeatAlertJob of(Long meetupId, Instant now) {
        return new SeatAlertJob(meetupId, now);
    }

    public void markProcessed(Instant now) {
        this.processedAt = now;
    }

    public Long id() {
        return id;
    }

    public Instant processedAt() {
        return processedAt;
    }

    public Long meetupId() {
        return meetupId;
    }
}
