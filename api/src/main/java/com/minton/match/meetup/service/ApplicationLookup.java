package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.ApplicationRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 승인과 거절이 <b>잠글 글의 번호</b>를 얻는다.
 *
 * <p><b>왜 별도 트랜잭션인가.</b> 승인과 거절은 신청 번호만 받는데 잠글 것은 모집 글이다. 같은 트랜잭션에서
 * 신청을 먼저 읽으면 그 읽기가 스냅숏을 정해, 잠근 뒤에 세는 인원이 잠그기 전 시점을 본다
 * ({@code REPEATABLE READ}). 신청을 타고 들어가 한 번에 잠그는 것도 안 된다 — Hibernate가
 * {@code for update of m1_0}으로 내보내 신청 쪽은 잠금 없이 읽히고, 그 읽기가 다시 스냅숏을 정한다
 * (2027-01-01에 공통 세션이 찾음).
 *
 * <p>그래서 번호만 따로 얻는다. <b>신청이 달린 글은 바뀌지 않으므로</b> 먼저 읽어도 안전하다. 본 트랜잭션은
 * 다른 쓰기들과 똑같이 {@code findByIdForUpdate(meetupId)}로 시작한다.
 *
 * <p><b>반드시 본 트랜잭션을 열기 전에 불러야 한다.</b> 트랜잭션 안에서 {@code REQUIRES_NEW}로 부르면
 * 연결을 둘 쥐게 되고, 동시 요청이 풀 크기를 넘는 순간 모두 첫 연결을 쥔 채 두 번째를 기다려 서로를 막는다.
 * 2027-01-01에 app 세션이 서로 다른 글 20개를 동시에 승인해 재현했다 — 20건 모두 30초 뒤 실패했고 그동안
 * 다른 API도 연결을 얻지 못했다. 그래서 컨트롤러가 트랜잭션 밖에서 이것을 먼저 부르고, 얻은 번호를 넘긴다.
 */
@Component
public class ApplicationLookup {

    private final ApplicationRepository applicationRepository;

    public ApplicationLookup(ApplicationRepository applicationRepository) {
        this.applicationRepository = applicationRepository;
    }

    @Transactional(readOnly = true)
    public Long meetupIdOf(Long applicationId) {
        return applicationRepository
                .findMeetupId(applicationId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.APPLICATION_NOT_FOUND));
    }
}
