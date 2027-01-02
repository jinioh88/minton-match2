package com.minton.match.meetup.repository;

import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ParticipantRepository extends JpaRepository<Participant, Long> {

    /**
     * 구간에 참가 중인 인원 수.
     *
     * <p><b>반드시 글 행을 잠근 뒤에 불러야 한다.</b> 먼저 세고 잠그면 MySQL의 기본 격리 수준
     * ({@code REPEATABLE READ})에서 두 요청이 같은 수를 보고 통과해 정원을 넘긴다 (C3, ADR 0004).
     */
    int countBySlotIdAndStatus(Long slotId, ParticipationStatus status);

    /** 여러 구간의 참가 인원을 한 번에 센다. 목록에서 카드마다 세지 않으려고 쓴다. */
    @Query("select p.slotId as slotId, count(p) as count from Participant p"
            + " where p.slotId in :slotIds and p.status = :status group by p.slotId")
    List<SlotCount> countBySlotIds(
            @Param("slotIds") Collection<Long> slotIds, @Param("status") ParticipationStatus status);

    /** 이 회원이 이 글에 남긴 <b>가장 최근</b> 참가 기록. */
    Optional<Participant> findFirstByMeetupIdAndMemberIdOrderByIdDesc(Long meetupId, Long memberId);

    boolean existsByMeetupIdAndMemberIdAndStatus(Long meetupId, Long memberId, ParticipationStatus status);

    Optional<Participant> findFirstByMeetupIdAndMemberIdAndStatus(
            Long meetupId, Long memberId, ParticipationStatus status);

    /** 참가자 목록. 먼저 승인된 사람이 앞이다. */
    List<Participant> findAllByMeetupIdAndStatusInOrderByIdAsc(
            Long meetupId, Collection<ParticipationStatus> statuses);

    List<Participant> findAllByMeetupIdAndStatus(Long meetupId, ParticipationStatus status);

    /** 이 구간을 가리키는 참가가 하나라도 있는지. 취소된 기록까지 센다 (D57). */
    boolean existsBySlotId(Long slotId);

    /**
     * 이 참가가 달린 글의 번호만 읽는다.
     *
     * <p>내보내기가 잠글 글을 찾는 데 쓴다. <b>반드시 별도 트랜잭션에서 불러야 한다</b>
     * ({@link com.minton.match.meetup.service.ParticipantLookup}). 이유는 그쪽에 적었다.
     */
    @Query("select p.meetupId from Participant p where p.id = :participantId")
    Optional<Long> findMeetupId(@Param("participantId") Long participantId);

    /** 참가 중인 사람들의 급수. 급수 구성(B9)에 더한다. */
    @Query("select p.skillLevel as skillLevel, p.meetupId as meetupId, count(p) as count from Participant p"
            + " where p.meetupId in :meetupIds and p.status = :status group by p.meetupId, p.skillLevel")
    List<CompositionCount> countSkillLevels(
            @Param("meetupIds") Collection<Long> meetupIds, @Param("status") ParticipationStatus status);

    /** 구간 번호와 인원 수 묶음. */
    interface SlotCount {
        Long getSlotId();

        long getCount();
    }

    /** 글과 급수별 인원 수 묶음. */
    interface CompositionCount {
        Long getMeetupId();

        com.minton.match.common.domain.SkillLevel getSkillLevel();

        long getCount();
    }
}
