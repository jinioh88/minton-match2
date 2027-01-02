package com.minton.match.meetup.repository;

import com.minton.match.common.reference.Area;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MeetupRepository extends JpaRepository<Meetup, Long> {

    /**
     * 모집 글을 찾으면서 그 행을 잠근다. 잠겨 있으면 기다리지 않고 바로 실패한다(`FOR UPDATE NOWAIT`).
     *
     * <p><b>신청, 승인, 거절, 참가 취소, 마감, 글 취소가 모두 이 잠금을 먼저 잡는다.</b> 이 글에 대한 상태 변경을
     * 한 번에 하나씩 지나가게 해, 정원을 세는 것과 글의 상태를 보는 것이 같은 순간을 보도록 만든다.
     *
     * <p>구간 행만 잠그면 충분하지 않다. 승인이 구간을 잠그고 인원을 세는 사이에 주최자가 글을 취소하면,
     * 취소된 글에 참가자가 생긴다. 잠그는 것을 글 하나로 모으면 그런 틈이 없고 잠금 순서를 고민할 일도 없다.
     * 모임 하나의 신청과 승인이 줄을 서지만, 한 모임의 인원은 많아야 수십 명이라 문제되지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
    @Query("select m from Meetup m where m.id = :id")
    Optional<Meetup> findByIdForUpdate(@Param("id") Long id);

    /**
     * 같은 주최자가 같은 시각, 같은 동네, 같은 장소에 올려 둔 모집 중인 글 (D35).
     *
     * <p>장소 이름은 MySQL의 기본 콜레이션이 대소문자를 구분하지 않아 그대로 비교한다.
     */
    Optional<Meetup> findFirstByHostIdAndStatusAndStartAtAndAreaAndPlaceName(
            Long hostId, MeetupStatus status, Instant startAt, Area area, String placeName);

    /** 이 회원이 올려 둔 모집 중인 글 수 (D30). */
    int countByHostIdAndStatus(Long hostId, MeetupStatus status);

    /** 시작 시각이 지났는데 아직 모집 중인 글. 자동 마감이 처리한다(B6, D32). */
    @Query("select m from Meetup m where m.status = com.minton.match.meetup.domain.MeetupStatus.OPEN"
            + " and m.startAt <= :now")
    List<Meetup> findStartedButOpen(@Param("now") Instant now);

    /**
     * 같은 시간에 <b>내가 연 모임이나 참가 중인 모임</b>이 있으면 그 번호 (D56).
     *
     * <p>시간이 겹치는 기준은 두 모임의 시작~종료가 조금이라도 겹치는 것이다. 취소된 모임과 이미 시작한 모임, <b>지금 보고 있는 글
     * 자신</b>은 뺀다.
     */
    @Query("select m.id from Meetup m where m.id <> :selfId"
            + " and m.status <> com.minton.match.meetup.domain.MeetupStatus.CANCELED"
            + " and m.startAt > :now and m.startAt < :endAt and m.endAt > :startAt"
            + " and (m.hostId = :memberId or exists ("
            + "   select 1 from Participant p where p.meetup = m and p.memberId = :memberId"
            + "   and p.status = com.minton.match.meetup.domain.ParticipationStatus.JOINED))"
            + " order by m.startAt asc")
    List<Long> findGoingMeetupIdsAt(
            @Param("memberId") Long memberId,
            @Param("selfId") Long selfId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("now") Instant now);

    /** 같은 시간에 <b>승인을 기다리는 신청</b>이 있으면 그 모임 번호 (D56). */
    @Query("select m.id from Meetup m where m.id <> :selfId"
            + " and m.status <> com.minton.match.meetup.domain.MeetupStatus.CANCELED"
            + " and m.startAt > :now and m.startAt < :endAt and m.endAt > :startAt"
            + " and exists ("
            + "   select 1 from Application a where a.meetup = m and a.memberId = :memberId"
            + "   and a.status = com.minton.match.meetup.domain.ApplicationStatus.PENDING)"
            + " order by m.startAt asc")
    List<Long> findAppliedMeetupIdsAt(
            @Param("memberId") Long memberId,
            @Param("selfId") Long selfId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("now") Instant now);

    /**
     * 이 사이에 시작하는 글. 취소된 글은 뺀다.
     *
     * <p>모임 전 안내(N6)가 보낼 후보를 고르는 데 쓴다. 안내 시각은 글마다 `시작 전날 저녁 8시`라 조건으로
     * 적을 수 없어, <b>넉넉한 범위로 후보를 읽고 나서 자바에서 가린다.</b> 시작까지 가장 먼 경우가 28시간이다
     * (전날 20시에 안내하고 다음 날 23시 30분에 시작).
     */
    @Query("select m from Meetup m"
            + " where m.startAt > :from and m.startAt <= :to"
            + " and m.status <> com.minton.match.meetup.domain.MeetupStatus.CANCELED"
            + " order by m.startAt asc")
    List<Meetup> findStartingBetween(@Param("from") Instant from, @Param("to") Instant to);

    /** 시작 시각이 지난 모집 중인 글을 한 번에 마감한다. */
    @Modifying(clearAutomatically = true)
    @Query("update Meetup m set m.status = com.minton.match.meetup.domain.MeetupStatus.CLOSED"
            + " where m.status = com.minton.match.meetup.domain.MeetupStatus.OPEN and m.startAt <= :now")
    int closeStarted(@Param("now") Instant now);
}
