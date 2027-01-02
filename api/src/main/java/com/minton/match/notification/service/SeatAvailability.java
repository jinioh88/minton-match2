package com.minton.match.notification.service;

import java.time.Instant;

/**
 * 빈자리 알림을 보낼 때 <b>아직 그 사람이 갈 자리가 남아 있는지</b> 묻는 곳 (N7).
 *
 * <p>N7이 "아침에도 자리가 남아 있으면 보낸다"고 정했다. 밤에 만들어 미룬 알림은 아침까지 열 시간을 기다리니
 * 그사이 자리가 다 찰 수 있다. 미루지 않은 알림도 발송기가 집기까지 몇 초가 걸린다.
 *
 * <p><b>알림 묶음이 모임을 모르게 하려고 문을 여기에 둔다.</b> 기대는 방향은 모임 → 알림 한쪽이다
 * ({@code MeetupNotifier}). 그래서 이 물음만 여기서 정하고, 답은 모임 쪽이 끼운다.
 */
public interface SeatAvailability {

    /**
     * 이 사람이 이 글에서 신청할 자리가 아직 있는지.
     *
     * <p>급수가 드는 구간, 남은 자리, 성별 조건, 모집 중인지, 시작 전인지를 모두 본다. 글이나 회원이 없으면
     * 거짓이다.
     */
    boolean hasSeatFor(Long meetupId, Long memberId, Instant now);
}
