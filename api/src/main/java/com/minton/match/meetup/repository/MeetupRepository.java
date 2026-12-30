package com.minton.match.meetup.repository;

import com.minton.match.common.reference.Area;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MeetupRepository extends JpaRepository<Meetup, Long> {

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

    /** 시작 시각이 지난 모집 중인 글을 한 번에 마감한다. */
    @Modifying(clearAutomatically = true)
    @Query("update Meetup m set m.status = com.minton.match.meetup.domain.MeetupStatus.CLOSED"
            + " where m.status = com.minton.match.meetup.domain.MeetupStatus.OPEN and m.startAt <= :now")
    int closeStarted(@Param("now") Instant now);
}
