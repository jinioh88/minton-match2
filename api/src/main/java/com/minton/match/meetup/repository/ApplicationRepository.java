package com.minton.match.meetup.repository;

import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    /**
     * 이 회원이 이 글에 낸 <b>가장 최근</b> 신청.
     *
     * <p>취소하고 다시 신청할 수 있어(D38) 기록이 여럿일 수 있다. 화면에 보여줄 것은 최근 것 하나다.
     */
    Optional<Application> findFirstByMeetupIdAndMemberIdOrderByIdDesc(Long meetupId, Long memberId);

    /** 이 회원이 이 글에 낸 신청 중 해당 상태인 것이 있는지. */
    boolean existsByMeetupIdAndMemberIdAndStatus(Long meetupId, Long memberId, ApplicationStatus status);

    /** 이 회원이 이 글에 낸 기다리는 신청. 승인 전 취소에 쓴다. */
    Optional<Application> findFirstByMeetupIdAndMemberIdAndStatus(
            Long meetupId, Long memberId, ApplicationStatus status);

    /** 신청자 목록. 먼저 신청한 사람이 앞이다. */
    List<Application> findAllByMeetupIdAndStatusInOrderByIdAsc(Long meetupId, Collection<ApplicationStatus> statuses);

    int countByMeetupIdAndStatus(Long meetupId, ApplicationStatus status);

    /**
     * 이 신청이 달린 글의 번호만 읽는다.
     *
     * <p>승인과 거절이 잠글 글을 찾는 데 쓴다. <b>반드시 별도 트랜잭션에서 불러야 한다</b>
     * ({@link com.minton.match.meetup.service.ApplicationLookup}). 이유는 그쪽에 적었다.
     */
    @Query("select a.meetupId from Application a where a.id = :applicationId")
    Optional<Long> findMeetupId(@Param("applicationId") Long applicationId);

    /** 여러 글의 기다리는 신청 수를 한 번에 센다. 내 모임 목록에서 쓴다(A10). */
    @Query("select a.meetupId as meetupId, count(a) as count from Application a"
            + " where a.meetupId in :meetupIds and a.status = :status group by a.meetupId")
    List<MeetupCount> countByMeetupIds(
            @Param("meetupIds") Collection<Long> meetupIds, @Param("status") ApplicationStatus status);

    /**
     * 시작 시각이 지난 글의 기다리는 신청을 한 번에 만료로 바꾼다 (D37).
     *
     * <p>읽어서 덮어쓰지 않는 이유가 있다. 읽은 뒤 바꾸면 그사이 승인되거나 취소된 신청까지 만료로 덮어쓴다.
     * {@code status = PENDING}을 조건에 두면 그 순간 기다리고 있던 것만 바뀐다.
     */
    @Modifying(clearAutomatically = true)
    @Query("update Application a"
            + " set a.status = com.minton.match.meetup.domain.ApplicationStatus.EXPIRED, a.decidedAt = :now"
            + " where a.status = com.minton.match.meetup.domain.ApplicationStatus.PENDING"
            + " and a.meetup.id in (select m.id from Meetup m where m.startAt <= :now)")
    int expirePending(@Param("now") Instant now);

    /** 이 글에서 기다리는 신청 모두. 글을 취소할 때 함께 정리한다(D41). */
    List<Application> findAllByMeetupIdAndStatus(Long meetupId, ApplicationStatus status);

    /** 이 구간을 가리키는 신청이 하나라도 있는지. 거절·취소·만료된 기록까지 센다 (D57). */
    boolean existsBySlotId(Long slotId);

    /** 글 번호와 개수 묶음. */
    interface MeetupCount {
        Long getMeetupId();

        long getCount();
    }
}
