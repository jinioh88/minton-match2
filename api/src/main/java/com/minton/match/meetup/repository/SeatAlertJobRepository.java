package com.minton.match.meetup.repository;

import com.minton.match.meetup.domain.SeatAlertJob;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatAlertJobRepository extends JpaRepository<SeatAlertJob, Long> {

    /** 아직 처리하지 않은 것. 만든 차례대로 본다. */
    @Query("select j.id from SeatAlertJob j where j.processedAt is null order by j.id asc")
    List<Long> findTodoIds(Limit limit);

    /**
     * 처리했다고 표시한다. <b>조건부 갱신이라 두 작업이 같은 것을 함께 집지 못한다.</b>
     *
     * <p>알림 발송기의 집기와 같은 방식이다. 읽어서 보고 바꾸면 그사이 다른 작업이 같은 것을 집어 회원 전체를
     * 두 번 훑는다.
     *
     * @return 1이면 내가 집은 것이다
     */
    @Modifying(flushAutomatically = true)
    @Query("update SeatAlertJob j set j.processedAt = :now where j.id = :id and j.processedAt is null")
    int claim(@Param("id") Long id, @Param("now") Instant now);

    /** 처리한 지 오래된 것을 지운다. 쌓아 둘 이유가 없다. */
    @Modifying
    @Query("delete from SeatAlertJob j where j.processedAt is not null and j.processedAt < :before")
    int deleteProcessedBefore(@Param("before") Instant before);
}
