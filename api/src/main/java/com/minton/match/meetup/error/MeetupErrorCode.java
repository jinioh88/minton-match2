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

    // 참가자 내보내기 (C11, N4, N5)
    PARTICIPANT_NOT_FOUND("참가자를 찾을 수 없어요", HttpStatus.NOT_FOUND),
    /**
     * 이미 끝난 참가다 — 상대가 먼저 취소했거나 이미 내보냈다.
     *
     * <p>답을 놓쳐 다시 보냈을 때도 이 코드가 난다. 정말 내보내졌는지는 참가자 보기에서 그 번호의 상태로 확인한다 (app R10 ④).
     */
    PARTICIPANT_NOT_JOINED("이미 참가가 끝난 사람이에요", HttpStatus.CONFLICT),
    /** 내보내진 사람은 그 글에 다시 신청할 수 없다 (N5). 거절과 나란한 값이다 (D39). */
    REMOVED_BY_HOST("주최자가 참가를 취소한 모임이에요", HttpStatus.CONFLICT),

    // 마감과 취소 (S11)
    MEETUP_NOT_OPEN("모집이 끝난 모임이에요", HttpStatus.CONFLICT),
    MEETUP_CANCELED("취소된 모임이에요", HttpStatus.CONFLICT),
    MEETUP_ALREADY_CANCELED("이미 취소한 모임이에요", HttpStatus.CONFLICT),
    MEETUP_ALREADY_STARTED("이미 시작한 모임이에요", HttpStatus.CONFLICT),

    // 글 수정 (S11의 나머지, N1·N2)
    /**
     * 그사이 다른 기기나 웹에서 먼저 고쳤다 (web R9 ⑥).
     *
     * <p>응답에 <b>지금 상세</b>를 함께 담아 화면이 다시 채울 수 있게 한다. 형식이 달라 별도 예외를 쓴다.
     */
    MEETUP_VERSION_MISMATCH("그사이 모집 글이 바뀌었어요", HttpStatus.CONFLICT),
    /**
     * 기다리는 신청자나 참가자가 있는 구간을 지우려 했다 (N2).
     *
     * <p>문구에 <b>실제 급수</b>를 채워 보낸다. 고정 문구로는 어느 구간이 왜 막혔는지 알 수 없다 (app R10 ⑤).
     */
    SLOT_IN_USE("이 구간에 기다리는 신청자나 참가자가 있어요", HttpStatus.CONFLICT),
    /** 구간의 급수 범위를 좁혀 그 구간의 신청이나 참가가 밖으로 나간다 (N2). 문구에 실제 급수를 채운다. */
    SLOT_RANGE_EXCLUDES_MEMBERS("이 구간에 맞지 않게 되는 사람이 있어요", HttpStatus.CONFLICT),
    /** 인원을 이미 승인한 사람보다 적게 하려 했다 (N2). 문구에 실제 인원을 채운다. */
    SLOT_CAPACITY_BELOW_TAKEN("이미 승인한 사람보다 적게 줄일 수 없어요", HttpStatus.CONFLICT),
    /** 성별 조건을 좁혀 신청자나 참가자가 벗어난다 (N2). */
    GENDER_CONDITION_EXCLUDES_MEMBERS(
            "신청자나 참가자 가운데 조건에 맞지 않는 사람이 있어요", HttpStatus.CONFLICT),
    /** 그 글의 구간이 아닌 번호를 보냈다. */
    SLOT_NOT_FOUND("고칠 급수 구간을 찾을 수 없어요", HttpStatus.BAD_REQUEST);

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
