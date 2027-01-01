package com.minton.match.meetup.repository;

import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.Participant;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 내 모임 (S12, A10).
 *
 * <p>예정과 지난 모임은 <b>종료 시각</b>으로 가른다(D52). 치고 있는 중에도 찾을 수 있어야 한다.
 *
 * <p>정렬 방향이 반대라 자리표 조건도 반대가 된다. 한 쿼리에 방향을 넘기면 읽기 어려워 두 개로 나눴다.
 */
public interface MyMeetupRepository extends JpaRepository<Meetup, Long> {

    String MINE = " and ("
            + "  (:host = true and m.hostId = :memberId)"
            + "  or (:applicant = true and exists ("
            + "    select 1 from Application a where a.meetup = m and a.memberId = :memberId))"
            + "  or (:participant = true and exists ("
            + "    select 1 from Participant p where p.meetup = m and p.memberId = :memberId)))";

    /** 아직 끝나지 않은 모임. 시작이 이른 순서다. */
    @Query("select m from Meetup m where m.endAt > :now" + MINE
            + " and (:cursorStartAt is null or m.startAt > :cursorStartAt"
            + "   or (m.startAt = :cursorStartAt and m.id > :cursorId))"
            + " order by m.startAt asc, m.id asc")
    List<Meetup> findUpcoming(
            @Param("memberId") Long memberId,
            @Param("host") boolean host,
            @Param("applicant") boolean applicant,
            @Param("participant") boolean participant,
            @Param("now") Instant now,
            @Param("cursorStartAt") Instant cursorStartAt,
            @Param("cursorId") Long cursorId,
            Limit limit);

    /** 끝난 모임. 최근 순서다. */
    @Query("select m from Meetup m where m.endAt <= :now" + MINE
            + " and (:cursorStartAt is null or m.startAt < :cursorStartAt"
            + "   or (m.startAt = :cursorStartAt and m.id < :cursorId))"
            + " order by m.startAt desc, m.id desc")
    List<Meetup> findPast(
            @Param("memberId") Long memberId,
            @Param("host") boolean host,
            @Param("applicant") boolean applicant,
            @Param("participant") boolean participant,
            @Param("now") Instant now,
            @Param("cursorStartAt") Instant cursorStartAt,
            @Param("cursorId") Long cursorId,
            Limit limit);

    /** 이 회원이 이 글들에 낸 신청 모두. 최근 것이 앞이다. */
    @Query("select a from Application a where a.memberId = :memberId and a.meetupId in :meetupIds"
            + " order by a.id desc")
    List<Application> findMyApplications(
            @Param("memberId") Long memberId, @Param("meetupIds") Collection<Long> meetupIds);

    /** 이 회원이 이 글들에 남긴 참가 기록 모두. 최근 것이 앞이다. */
    @Query("select p from Participant p where p.memberId = :memberId and p.meetupId in :meetupIds"
            + " order by p.id desc")
    List<Participant> findMyParticipations(
            @Param("memberId") Long memberId, @Param("meetupIds") Collection<Long> meetupIds);
}
