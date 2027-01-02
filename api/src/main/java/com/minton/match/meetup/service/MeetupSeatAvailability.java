package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.member.domain.Member;
import com.minton.match.member.repository.MemberRepository;
import com.minton.match.notification.service.SeatAvailability;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 빈자리 알림을 보낼 때 자리가 남았는지 본다 (N7).
 *
 * <p>{@link SeatAvailability}를 모임 쪽에서 끼운다. 판단은 화면의 `신청할 수 있음`과 같은 것을 쓴다
 * ({@link MeetupView#isForMember}) — 알림을 눌러 들어갔는데 신청 단추가 없으면 안 되기 때문이다.
 *
 * <p><b>잠그지 않고 읽는다.</b> 보내도 되는지 보는 것뿐이라, 읽은 직후 자리가 차는 것까지 막을 필요는 없다.
 * 막으려면 발송이 모집 글 행을 쥐게 되는데, 그쪽이 훨씬 나쁘다.
 */
@Component
public class MeetupSeatAvailability implements SeatAvailability {

    private final MeetupRepository meetupRepository;
    private final MemberRepository memberRepository;
    private final MeetupViewFactory viewFactory;

    public MeetupSeatAvailability(
            MeetupRepository meetupRepository, MemberRepository memberRepository, MeetupViewFactory viewFactory) {
        this.meetupRepository = meetupRepository;
        this.memberRepository = memberRepository;
        this.viewFactory = viewFactory;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasSeatFor(Long meetupId, Long memberId, Instant now) {
        if (meetupId == null || memberId == null) {
            return false;
        }
        Meetup meetup = meetupRepository.findById(meetupId).orElse(null);
        if (meetup == null || meetup.hasStarted(now)) {
            return false;
        }
        Member member = memberRepository.findById(memberId).orElse(null);
        if (member == null) {
            return false;
        }
        return viewFactory.of(meetup).isForMember(memberId, member.skillLevel(), member.gender());
    }
}
