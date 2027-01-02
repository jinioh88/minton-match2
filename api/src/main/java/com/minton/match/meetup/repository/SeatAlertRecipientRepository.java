package com.minton.match.meetup.repository;

import com.minton.match.member.domain.Member;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 빈자리 알림을 받을 사람을 고른다 (S14, B8).
 *
 * <p>조건은 여섯이다 — 급수가 그 구간에 들고, 동네가 선호 동네에 있고, 성별 조건이 맞고, 내가 올린 글이
 * 아니고, 이미 신청하거나 참가하고 있지 않고, 거절당하거나 내보내지지도 않았다.
 *
 * <p><b>요일과 시간대(B8)는 이번 주에 쓰지 않는다.</b> 관심 조건을 저장하는 화면(S17)이 없어 프로필의
 * 급수와 선호 동네를 쓴다. <b>차단(S19)도 아직 없어 빼지 못한다.</b>
 */
public interface SeatAlertRecipientRepository extends JpaRepository<Member, Long> {

    /**
     * 이 구간의 빈자리를 알릴 회원.
     *
     * <p>한 번에 다 읽지 않고 번호 순서로 이어 읽는다. 회원이 늘어도 한 번에 쥐는 양이 일정하다.
     *
     * <p>성별 조건은 <b>맞는 성별 목록</b>으로 풀어 받는다 ({@code GenderCondition.allowedGenders}). 조건 자체를
     * 값으로 넘겨 열거형 문자와 비교하면 Hibernate가 형을 알아내지 못한다.
     *
     * @param afterId 이 번호보다 큰 회원만. 처음에는 0을 준다
     */
    @Query("select m from Member m"
            + " where m.id > :afterId"
            + "   and m.status = com.minton.match.member.domain.MemberStatus.ACTIVE"
            + "   and m.id <> :hostId"
            + "   and m.skillLevel is not null"
            + "   and m.skillLevel in :levels"
            + "   and m.gender in :genders"
            + "   and exists (select 1 from MemberArea a where a.member = m and a.area = :area)"
            + "   and not exists ("
            + "        select 1 from Application ap where ap.memberId = m.id and ap.meetupId = :meetupId"
            + "          and ap.status in (com.minton.match.meetup.domain.ApplicationStatus.PENDING,"
            + "                            com.minton.match.meetup.domain.ApplicationStatus.REJECTED))"
            + "   and not exists ("
            + "        select 1 from Participant p where p.memberId = m.id and p.meetupId = :meetupId"
            + "          and p.status in (com.minton.match.meetup.domain.ParticipationStatus.JOINED,"
            + "                            com.minton.match.meetup.domain.ParticipationStatus.REMOVED_BY_HOST))"
            + " order by m.id asc")
    List<Member> findRecipients(
            @Param("afterId") Long afterId,
            @Param("hostId") Long hostId,
            @Param("meetupId") Long meetupId,
            @Param("area") com.minton.match.common.reference.Area area,
            @Param("genders") List<com.minton.match.common.domain.Gender> genders,
            @Param("levels") List<com.minton.match.common.domain.SkillLevel> levels,
            Limit limit);
}
