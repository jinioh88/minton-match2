package com.minton.match.meetup.service;

import java.time.Instant;

/**
 * 주최자가 신청자를 판단하는 숫자들 (C7).
 *
 * @param participationCount 참여 횟수 (A5). 참가와 주최를 합친 수다 (D44, D53)
 * @param noShowCount 노쇼 횟수. <b>노쇼 표시(S22)가 아직 없어 늘 0이다</b>
 * @param playedTogetherCount 나와 함께 친 횟수
 * @param joinedAt 가입 시기 (A5)
 */
public record MemberStats(
        int participationCount, int noShowCount, int playedTogetherCount, Instant joinedAt) {

    /** 첫 참여인지 (A5). 화면에 `첫 참여`로 표시한다. */
    public boolean firstTime() {
        return participationCount == 0;
    }
}
