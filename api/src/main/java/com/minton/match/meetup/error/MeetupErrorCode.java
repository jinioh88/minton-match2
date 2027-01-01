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
    MEETUP_DUPLICATED("같은 시각, 같은 장소에 올린 글이 이미 있어요", HttpStatus.CONFLICT),

    // 신청과 승인 (S07, S08)
    NOT_HOST("내가 올린 모집 글이 아니에요", HttpStatus.FORBIDDEN),
    NO_SLOT_FOR_MY_LEVEL("내 급수로 갈 수 있는 자리가 없어요", HttpStatus.BAD_REQUEST),
    GENDER_NOT_MATCHED("성별 조건이 맞지 않아요", HttpStatus.BAD_REQUEST),
    HOST_CANNOT_APPLY("내가 올린 모임에는 신청할 수 없어요", HttpStatus.BAD_REQUEST),
    ALREADY_APPLIED("이미 신청했어요", HttpStatus.CONFLICT),
    ALREADY_PARTICIPATING("이미 참가하고 있어요", HttpStatus.CONFLICT),
    APPLICATION_REJECTED("주최자가 신청을 받지 않았어요", HttpStatus.CONFLICT),
    /**
     * 자리가 찼다.
     *
     * <p>문구는 신청자와 주최자 <b>양쪽에 맞아야 한다.</b> 신청할 때도 나고 승인할 때도 나는데, 승인하는 주최자에게
     * `내 급수 구간`이라고 하면 자기 급수로 읽힌다 (app R8).
     */
    SLOT_FULL("이 구간의 자리가 모두 찼어요", HttpStatus.CONFLICT),
    APPLICATION_NOT_FOUND("신청을 찾을 수 없어요", HttpStatus.NOT_FOUND),
    APPLICATION_NOT_PENDING("이미 처리한 신청이에요", HttpStatus.CONFLICT),
    ALREADY_APPROVED("이미 승인된 신청이에요. 참가 취소를 해 주세요", HttpStatus.CONFLICT),

    // 참가 취소 (S10)
    PARTICIPATION_NOT_FOUND("참가하고 있지 않아요", HttpStatus.NOT_FOUND),

    // 마감과 취소 (S11)
    MEETUP_NOT_OPEN("모집이 끝난 모임이에요", HttpStatus.CONFLICT),
    MEETUP_CANCELED("취소된 모임이에요", HttpStatus.CONFLICT),
    MEETUP_ALREADY_CANCELED("이미 취소한 모임이에요", HttpStatus.CONFLICT),
    MEETUP_ALREADY_STARTED("이미 시작한 모임이에요", HttpStatus.CONFLICT);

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
