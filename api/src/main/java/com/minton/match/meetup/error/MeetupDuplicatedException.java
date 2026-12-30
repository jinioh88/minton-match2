package com.minton.match.meetup.error;

import com.minton.match.common.error.BusinessException;

/**
 * 같은 글을 또 올렸을 때 (D35).
 *
 * <p>먼저 올라간 글의 번호를 함께 들고 간다. 앱은 오류로 보여주지 말고 그 글의 상세로 보낸다. 공통 오류 형식에 모든 응답이 쓰지 않는 칸을 더하지 않으려고
 * 이 응답만 별도 형식으로 내보낸다.
 */
public class MeetupDuplicatedException extends BusinessException {

    private final Long meetupId;

    public MeetupDuplicatedException(Long meetupId) {
        super(MeetupErrorCode.MEETUP_DUPLICATED, "이미 올라간 글: " + meetupId);
        this.meetupId = meetupId;
    }

    public Long meetupId() {
        return meetupId;
    }
}
