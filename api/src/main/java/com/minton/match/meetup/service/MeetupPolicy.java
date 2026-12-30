package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.support.Kst;
import com.minton.match.meetup.error.MeetupErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * 모집 글에 넣을 수 있는 값의 한도 (D18~D21, D30).
 *
 * <p>값은 2026-12-29에 사용자가 승인했다. 화면도 같은 한도를 쓴다.
 */
@Component
public class MeetupPolicy {

    /** 시각은 30분 단위로만 고른다(D18). */
    public static final int TIME_UNIT_MINUTES = 30;

    /** 모임 길이의 최대 (D18). 자정을 넘겨도 된다. */
    public static final Duration MAX_DURATION = Duration.ofHours(12);

    /** 오늘부터 며칠 뒤까지 올릴 수 있는지 (B11). */
    public static final int MAX_DAYS_AHEAD = 60;

    public static final int PLACE_NAME_MIN_LENGTH = 2;
    public static final int PLACE_NAME_MAX_LENGTH = 30;
    public static final int DESCRIPTION_MAX_LENGTH = 500;

    /** 급수 구간 수 (D20). 급수가 6단계라 더 쪼갤 수 없다. */
    public static final int MIN_SLOTS = 1;

    public static final int MAX_SLOTS = 6;

    /** 구간당 정원 (D20). 20명이면 코트 다섯 면이다. */
    public static final int MIN_CAPACITY = 1;

    public static final int MAX_CAPACITY = 20;

    /** 확보한 인원 (D20). */
    public static final int MIN_RESERVED = 1;

    public static final int MAX_RESERVED = 30;

    /** 참가비(원) (D21). 상한은 `0`을 하나 더 붙인 실수를 막는다. */
    public static final int MAX_FEE_WON = 100_000;

    /** 한 회원이 올려 둘 수 있는 모집 중인 글 수 (D30). */
    public static final int MAX_OPEN_MEETUPS = 10;

    /** 한 번에 가져올 목록 개수 (D23). */
    public static final int DEFAULT_PAGE_SIZE = 20;

    public static final int MAX_PAGE_SIZE = 50;

    /** 달력을 한 번에 볼 수 있는 기간. */
    public static final int MAX_CALENDAR_DAYS = 92;

    /**
     * 일시를 확인한다.
     *
     * <p>날짜는 한국 시간 기준으로 오늘부터 60일 뒤까지다(B11, D28). 지난 시각은 올릴 수 없다.
     */
    public void checkSchedule(Instant startAt, Instant endAt, Instant now) {
        checkTimeUnit(startAt);
        checkTimeUnit(endAt);

        if (!endAt.isAfter(startAt) || Duration.between(startAt, endAt).compareTo(MAX_DURATION) > 0) {
            throw new BusinessException(MeetupErrorCode.MEETUP_DURATION_INVALID, startAt + "~" + endAt);
        }
        if (!startAt.isAfter(now)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_DATE_OUT_OF_RANGE, "지난 시각: " + startAt);
        }
        LocalDate lastDay = Kst.today(now).plusDays(MAX_DAYS_AHEAD);
        if (Kst.dateOf(startAt).isAfter(lastDay)) {
            throw new BusinessException(
                    MeetupErrorCode.MEETUP_DATE_OUT_OF_RANGE, "60일을 넘음: " + Kst.dateOf(startAt));
        }
    }

    /** 분이 00이나 30이고 초는 0이어야 한다(D18). */
    private void checkTimeUnit(Instant at) {
        if (Kst.minuteOfHour(at) % TIME_UNIT_MINUTES != 0 || !Kst.hasNoSubMinute(at)) {
            throw new BusinessException(MeetupErrorCode.MEETUP_TIME_UNIT_INVALID, String.valueOf(at));
        }
    }

    /**
     * 장소 이름을 다듬고 길이를 확인한다 (D19).
     *
     * <p>앞뒤 공백을 턴 뒤에 길이를 재야 한다. 공백만 보내면 {@code @Size}는 통과하지만 다듬으면 빈 이름이 된다.
     */
    public String checkPlaceName(String placeName) {
        String stripped = placeName == null ? "" : placeName.strip();
        if (stripped.length() < PLACE_NAME_MIN_LENGTH || stripped.length() > PLACE_NAME_MAX_LENGTH) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "장소 이름 길이: " + stripped.length());
        }
        return stripped;
    }

    /** 목록 개수를 한도 안으로 맞춘다. */
    public int pageSize(Integer requested) {
        if (requested == null) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.clamp(requested, 1, MAX_PAGE_SIZE);
    }
}
