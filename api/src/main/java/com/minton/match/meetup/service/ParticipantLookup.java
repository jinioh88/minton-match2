package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.ParticipantRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내보내기가 <b>잠글 글의 번호</b>를 얻는다.
 *
 * <p>승인·거절의 {@link ApplicationLookup}과 같은 이유다. 내보내기는 참가 번호만 받는데 잠글 것은 모집 글이다. 같은 트랜잭션에서
 * 참가를 먼저 읽으면 그 읽기가 스냅숏을 정해, 잠근 뒤에 세는 인원이 잠그기 전 시점을 본다({@code REPEATABLE READ}).
 *
 * <p><b>반드시 본 트랜잭션을 열기 전에 불러야 한다.</b> 트랜잭션 안에서 {@code REQUIRES_NEW}로 부르면 연결을 둘 쥐게 되고, 동시 요청이
 * 풀 크기를 넘는 순간 서로를 막는다 (2027-01-01에 app 세션이 승인에서 재현했다).
 *
 * <p>참가가 달린 글은 바뀌지 않으므로 번호를 먼저 읽어도 안전하다.
 */
@Component
public class ParticipantLookup {

    private final ParticipantRepository participantRepository;

    public ParticipantLookup(ParticipantRepository participantRepository) {
        this.participantRepository = participantRepository;
    }

    @Transactional(readOnly = true)
    public Long meetupIdOf(Long participantId) {
        return participantRepository
                .findMeetupId(participantId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.PARTICIPANT_NOT_FOUND));
    }
}
