package com.minton.match.meetup.error;

import com.minton.match.common.error.ErrorCode;
import com.minton.match.meetup.service.MeetupPolicy;
import org.springframework.http.HttpStatus;

/**
 * 모집 글에서 쓰는 오류 코드 (S03~S06).
 *
 * <p>안내 문구에 숫자가 들어가는 것은 {@link MeetupPolicy}의 한도에서 만든다. 문구에 숫자를 따로 적으면 한도를 바꿀 때 안내가
 * 거짓말이 된다.
 */
public enum MeetupErrorCode implements ErrorCode {

    MEETUP_NOT_FOUND("모집 글을 찾을 수 없어요", HttpStatus.NOT_FOUND),
    SLOT_RANGE_OVERLAPPED("급수 구간이 서로 겹쳐요", HttpStatus.BAD_REQUEST),
    SLOT_RANGE_INVALID("급수 구간을 낮은 급수부터 골라 주세요", HttpStatus.BAD_REQUEST),
    MEETUP_DATE_OUT_OF_RANGE("오늘부터 60일 뒤까지만 올릴 수 있어요", HttpStatus.BAD_REQUEST),
    MEETUP_DURATION_INVALID("종료는 시작보다 늦고 12시간을 넘을 수 없어요", HttpStatus.BAD_REQUEST),
    MEETUP_TIME_UNIT_INVALID("시각은 30분 단위로 골라 주세요", HttpStatus.BAD_REQUEST),
    /** 목록을 나눠 불러오다 커서가 깨졌다. 앱은 처음부터 다시 부른다. */
    INVALID_CURSOR("목록을 처음부터 다시 불러와 주세요", HttpStatus.BAD_REQUEST),
    DATE_RANGE_TOO_WIDE("한 번에 볼 수 있는 기간을 넘었어요", HttpStatus.BAD_REQUEST),
    LOGIN_REQUIRED_FILTER("내 급수로 찾으려면 급수를 먼저 입력해 주세요", HttpStatus.BAD_REQUEST),
    MEETUP_LIMIT_EXCEEDED(
            "모집 중인 글은 " + MeetupPolicy.MAX_OPEN_MEETUPS + "개까지 올릴 수 있어요", HttpStatus.CONFLICT),
    MEETUP_DUPLICATED("같은 시각, 같은 장소에 올린 글이 이미 있어요", HttpStatus.CONFLICT);

    private final String message;
    private final HttpStatus status;

    MeetupErrorCode(String message, HttpStatus status) {
        this.message = message;
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
