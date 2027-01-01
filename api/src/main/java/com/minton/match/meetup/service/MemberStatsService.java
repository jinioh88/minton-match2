package com.minton.match.meetup.service;

import com.minton.match.meetup.repository.MemberStatsRepository;
import com.minton.match.member.domain.Member;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 신청자의 참여 기록을 센다 (C7, D44).
 *
 * <p>신청자 한 명마다 조회가 세 번 나간다. 한 모임의 신청자는 많아야 수십 명이라 지금은 이대로 두고, 느려지면 한 번에 세는 쿼리로 바꾼다.
 */
@Component
public class MemberStatsService {

    private final MemberStatsRepository memberStatsRepository;
    private final Clock clock;

    public MemberStatsService(MemberStatsRepository memberStatsRepository, Clock clock) {
        this.memberStatsRepository = memberStatsRepository;
        this.clock = clock;
    }

    /**
     * @param viewerId 보는 사람. 함께 친 횟수를 세는 기준이다
     */
    @Transactional(readOnly = true)
    public MemberStats of(Member member, Long viewerId) {
        Instant now = clock.instant();
        Long memberId = member.id();

        long asParticipant = memberStatsRepository.countJoinedAsParticipant(memberId, now);
        long asHost = memberStatsRepository.countHostedWithParticipants(memberId, now);
        long together = viewerId == null || viewerId.equals(memberId)
                ? 0
                : memberStatsRepository.countPlayedTogether(memberId, viewerId, now);

        return new MemberStats(
                (int) (asParticipant + asHost),
                // 노쇼 표시(S22)가 아직 없다. 기능이 생기면 여기서 센다
                0,
                (int) together,
                member.joinedAt());
    }
}
