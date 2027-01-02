package com.minton.match.notification.repository;

import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationStatus;
import com.minton.match.notification.domain.NotificationType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByDedupeKey(String dedupeKey);

    /**
     * 보낼 차례가 된 알림의 번호.
     *
     * <p>두 가지를 집는다 — <b>보낼 것</b>과, <b>`보내는 중`에 멈춘 채 5분이 지난 것</b>. 뒤의 것은 보내는
     * 도중에 서버가 꺼진 행이다. 회수하지 않으면 영영 그 상태로 남는다.
     *
     * <p>번호만 읽는 이유는, 실제로 집는 것은 {@link #claim}의 조건부 갱신이기 때문이다. 여기서 읽은 것을
     * 다른 작업이 먼저 가져갔으면 그 갱신이 0을 돌려준다.
     */
    @Query(
            """
            select n.id from Notification n
            where (n.status = com.minton.match.notification.domain.NotificationStatus.PENDING and n.sendAfter <= :now)
               or (n.status = com.minton.match.notification.domain.NotificationStatus.SENDING and n.claimedAt < :staleBefore)
            order by n.id asc
            """)
    List<Long> findDueIds(@Param("now") Instant now, @Param("staleBefore") Instant staleBefore, Limit limit);

    /**
     * 알림 하나를 집는다. <b>조건부 갱신이라 두 작업이 함께 집지 못한다.</b>
     *
     * <p>읽어서 상태를 보고 바꾸면, 그사이 다른 작업이 같은 행을 집어 같은 알림이 두 번 간다. 데이터베이스에서
     * 한 번에 바꾸면 먼저 온 쪽만 1을 받는다. 2027-W01에서 신청 만료를 고친 방식과 같다.
     *
     * <p><b>시도 횟수는 여기서 올리지 않는다.</b> 집기와 실제 발송 사이에 밤에 미루거나 그만두는 경우가 있어서,
     * 실제로 보내기로 한 뒤에 {@code Notification.countAttempt()}로 센다.
     *
     * @return 1이면 내가 집은 것이다. 0이면 다른 작업이 먼저 가져갔다
     */
    @Modifying(clearAutomatically = true)
    @Query(
            """
            update Notification n
               set n.status = com.minton.match.notification.domain.NotificationStatus.SENDING,
                   n.claimedAt = :now
             where n.id = :id
               and ((n.status = com.minton.match.notification.domain.NotificationStatus.PENDING and n.sendAfter <= :now)
                 or (n.status = com.minton.match.notification.domain.NotificationStatus.SENDING and n.claimedAt < :staleBefore))
            """)
    int claim(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    /** 한 회원에게 그날 실제로 보낸 빈자리 알림 수 (N8). 보낸 것만 센다. */
    @Query(
            """
            select count(n) from Notification n
            where n.memberId = :memberId
              and n.type = :type
              and n.status = com.minton.match.notification.domain.NotificationStatus.SENT
              and n.sentAt >= :from and n.sentAt < :to
            """)
    long countSentBetween(
            @Param("memberId") Long memberId,
            @Param("type") NotificationType type,
            @Param("from") Instant from,
            @Param("to") Instant to);

    /** 같은 글의 빈자리를 그날 이미 알렸는지 (N13). 하루 한 번까지다. */
    @Query(
            """
            select count(n) from Notification n
            where n.memberId = :memberId
              and n.meetupId = :meetupId
              and n.type = :type
              and n.status = com.minton.match.notification.domain.NotificationStatus.SENT
              and n.sentAt >= :from and n.sentAt < :to
            """)
    long countSentForMeetupBetween(
            @Param("memberId") Long memberId,
            @Param("meetupId") Long meetupId,
            @Param("type") NotificationType type,
            @Param("from") Instant from,
            @Param("to") Instant to);

    List<Notification> findAllByMemberIdAndStatus(Long memberId, NotificationStatus status);

    /**
     * 지울 차례가 된 알림의 번호 (N14).
     *
     * <p>번호를 먼저 읽는 이유는 <b>보낸 기록을 먼저 지워야 하기 때문</b>이다. 알림을 바로 지우면 가리키는
     * 곳이 없는 기록이 남는다. 묶음으로 나눠 읽어 큰 트랜잭션이 오래 잠그지 않게 한다.
     */
    @Query("select n.id from Notification n where n.createdAt < :before order by n.id asc")
    List<Long> findIdsCreatedBefore(@Param("before") Instant before, Limit limit);

    /** 탈퇴한 회원의 알림 번호 (N14). 한 회원의 것은 많아야 수십 건이라 한 번에 읽는다. */
    @Query("select n.id from Notification n where n.memberId = :memberId")
    List<Long> findIdsOfMember(@Param("memberId") Long memberId);

    @Modifying(flushAutomatically = true)
    @Query("delete from Notification n where n.id in :ids")
    int deleteAllByIdIn(@Param("ids") List<Long> ids);
}
