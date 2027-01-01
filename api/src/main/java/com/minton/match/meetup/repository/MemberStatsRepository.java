package com.minton.match.meetup.repository;

import com.minton.match.meetup.domain.Meetup;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 신청자를 판단하는 숫자들 (C7, D44, D53).
 *
 * <p>세는 기준은 <b>끝난 모임에 끝까지 남은 참가</b>다. 취소된 모임과 취소한 참가는 세지 않는다. 따로 저장하지 않고 그때그때 세는 것은 데이터
 * 모델의 결정이다 — 느려지면 그때 저장 방식을 본다.
 */
public interface MemberStatsRepository extends JpaRepository<Meetup, Long> {

    /** 참가자로 끝까지 남은 끝난 모임 수. */
    @Query("select count(p) from Participant p"
            + " where p.memberId = :memberId"
            + " and p.status = com.minton.match.meetup.domain.ParticipationStatus.JOINED"
            + " and p.meetup.endAt <= :now")
    long countJoinedAsParticipant(@Param("memberId") Long memberId, @Param("now") Instant now);

    /**
     * 주최자로 연 끝난 모임 중 <b>참가자가 한 명이라도 남은</b> 모임 수 (D53).
     *
     * <p>아무도 오지 않은 모임을 참여로 세면 혼자 올린 글만으로 횟수를 늘릴 수 있다.
     */
    @Query("select count(m) from Meetup m"
            + " where m.hostId = :memberId"
            + " and m.status <> com.minton.match.meetup.domain.MeetupStatus.CANCELED"
            + " and m.endAt <= :now"
            + " and exists (select 1 from Participant p where p.meetup = m"
            + "   and p.status = com.minton.match.meetup.domain.ParticipationStatus.JOINED)")
    long countHostedWithParticipants(@Param("memberId") Long memberId, @Param("now") Instant now);

    /**
     * 두 사람이 함께 남았던 끝난 모임 수 (C7).
     *
     * <p>주최자로 참여한 것도 함께 친 것으로 센다.
     */
    @Query("select count(m) from Meetup m"
            + " where m.status <> com.minton.match.meetup.domain.MeetupStatus.CANCELED"
            + " and m.endAt <= :now"
            + " and (m.hostId = :oneId or exists (select 1 from Participant p where p.meetup = m"
            + "   and p.memberId = :oneId"
            + "   and p.status = com.minton.match.meetup.domain.ParticipationStatus.JOINED))"
            + " and (m.hostId = :otherId or exists (select 1 from Participant p where p.meetup = m"
            + "   and p.memberId = :otherId"
            + "   and p.status = com.minton.match.meetup.domain.ParticipationStatus.JOINED))")
    long countPlayedTogether(
            @Param("oneId") Long oneId, @Param("otherId") Long otherId, @Param("now") Instant now);
}
