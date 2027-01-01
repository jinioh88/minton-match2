package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.web.dto.MeetupDetailResponse;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모집 글 상세 응답을 만든다.
 *
 * <p>별도 빈으로 둔 이유는 <b>트랜잭션 때문</b>이다. 글을 올리거나 마감한 뒤에도 같은 응답을 돌려주는데, 그 쓰기들은 잠금 경합 때 다시 해야 해서
 * 트랜잭션을 걸 수 없다. 같은 클래스 안의 {@code @Transactional} 메서드를 부르면 프록시를 타지 않아 트랜잭션이 걸리지 않으므로, 읽기
 * 트랜잭션이 필요한 이 조립을 다른 빈으로 뺐다.
 *
 * <p>글을 다시 읽는 조회가 한 번 더 나가지만, 쓰기 직후라 캐시에 있고 지연 로딩이 끊기는 것보다 낫다.
 */
@Component
public class MeetupDetailAssembler {

    private final MeetupRepository meetupRepository;
    private final MeetupViewFactory viewFactory;
    private final MyMeetupStateService myMeetupStateService;

    public MeetupDetailAssembler(
            MeetupRepository meetupRepository,
            MeetupViewFactory viewFactory,
            MyMeetupStateService myMeetupStateService) {
        this.meetupRepository = meetupRepository;
        this.viewFactory = viewFactory;
        this.myMeetupStateService = myMeetupStateService;
    }

    @Transactional(readOnly = true)
    public MeetupDetailResponse assemble(Long meetupId, MeetupViewer viewer, boolean profileRequired) {
        Meetup meetup = meetupRepository
                .findById(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId)));
        return MeetupDetailResponse.of(
                viewFactory.of(meetup), viewer, profileRequired, myMeetupStateService.of(meetup, viewer));
    }
}
