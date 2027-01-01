package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.service.MemberStats;
import java.time.Instant;

/**
 * 신청자를 판단하는 숫자들 (C7, A12).
 *
 * @param noShowCount 노쇼 표시(S22)가 아직 없어 늘 `0`이다
 * @param firstTime 참여 횟수가 0이면 참. 화면에 `첫 참여`로 표시한다 (A5)
 */
public record MemberStatsResponse(
        int participationCount,
        int noShowCount,
        int playedTogetherCount,
        boolean firstTime,
        Instant joinedAt) {

    public static MemberStatsResponse of(MemberStats stats) {
        return new MemberStatsResponse(
                stats.participationCount(),
                stats.noShowCount(),
                stats.playedTogetherCount(),
                stats.firstTime(),
                stats.joinedAt());
    }
}
