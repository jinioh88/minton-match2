package com.minton.match.meetup.error;

import com.minton.match.common.error.BusinessException;

/**
 * 글을 고치려는데 그사이 다른 기기나 웹에서 먼저 고쳤다 (web R9 ⑥).
 *
 * <p>화면은 고치던 내용을 버리고 <b>지금 글</b>로 다시 채워야 하므로, 오류만 돌려주면 한 번 더 조회해야 한다. 응답에 지금 상세를 함께 담으려고
 * 별도 예외를 쓴다. 같은 글을 또 올렸을 때({@link MeetupDuplicatedException}) 먼저 올라간 글 번호를 함께 보내는 것과 같은 방식이다.
 *
 * <p>상세를 여기에 담지 않고 <b>글 번호만</b> 담는 이유는, 상세를 조립하려면 읽기 트랜잭션이 필요한데 이 예외는 쓰기 트랜잭션이 되돌려지는
 * 중에 던져지기 때문이다. 조립은 트랜잭션이 끝난 뒤 예외를 받는 쪽에서 한다.
 */
public class MeetupVersionMismatchException extends BusinessException {

    private final Long meetupId;

    public MeetupVersionMismatchException(Long meetupId, int sentVersion, int currentVersion) {
        super(
                MeetupErrorCode.MEETUP_VERSION_MISMATCH,
                "보낸 판 " + sentVersion + ", 지금 판 " + currentVersion);
        this.meetupId = meetupId;
    }

    public Long meetupId() {
        return meetupId;
    }
}
