package com.minton.match.meetup.web;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.web.dto.MeetupDetailResponse;

/**
 * 판이 어긋났을 때 <b>이미 만들어 둔 지금 상세</b>를 들고 간다 (web R9 ⑥).
 *
 * <p>컨트롤러가 만들어 넣는다. 오류 처리기가 상세를 직접 만들게 하면 조립기와 회원 서비스를 주입해야 하는데, 그러면
 * {@code @RestControllerAdvice}가 웹 조각만 띄우는 다른 테스트에서도 그 빈들을 찾게 되어 엉뚱한 테스트가 깨진다.
 * <b>오류 처리기는 형식만 바꾸고 아무것도 주입받지 않는다.</b>
 *
 * <p>상세를 쓰기 트랜잭션 안에서 만들 수 없는 이유는, 그 트랜잭션이 이 예외로 <b>되돌려지는 중</b>이라서다.
 * 컨트롤러는 트랜잭션 밖에 있으므로 되돌려진 뒤의 값을 읽는다.
 */
public class MeetupVersionConflictException extends BusinessException {

    private final transient MeetupDetailResponse current;

    public MeetupVersionConflictException(MeetupDetailResponse current) {
        super(MeetupErrorCode.MEETUP_VERSION_MISMATCH);
        this.current = current;
    }

    public MeetupDetailResponse current() {
        return current;
    }
}
