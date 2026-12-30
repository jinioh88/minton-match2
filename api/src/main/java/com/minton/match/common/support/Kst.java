package com.minton.match.common.support;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 한국 시간. 저장과 응답은 UTC지만 <b>날짜로 찾는 것은 한국 시간 기준</b>이다(D28).
 *
 * <p>사용자가 달력에서 고르는 것은 한국 시간의 날짜이지 UTC 날짜가 아니다. 한국은 UTC+9라 UTC 날짜로 거르면 오전 9시 이전에 시작하는 모임이 전날로
 * 밀린다.
 */
public final class Kst {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private Kst() {}

    /** 지금의 한국 시간 날짜. */
    public static LocalDate today(Instant now) {
        return LocalDate.ofInstant(now, ZONE);
    }

    /** 이 날짜가 시작하는 순간 (한국 시간 00:00). */
    public static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZONE).toInstant();
    }

    /** 이 날짜가 끝나는 순간 (다음 날 한국 시간 00:00). 범위의 끝은 포함하지 않는다. */
    public static Instant endOfDayExclusive(LocalDate date) {
        return startOfDay(date.plusDays(1));
    }

    /** 이 순간이 속한 한국 시간 날짜. */
    public static LocalDate dateOf(Instant instant) {
        return LocalDate.ofInstant(instant, ZONE);
    }

    /** 한국 시간으로 본 분. 시각 단위 검증에 쓴다(D18). */
    public static int minuteOfHour(Instant instant) {
        return instant.atZone(ZONE).getMinute();
    }

    /** 한국 시간으로 본 초와 나노초가 모두 0인지. */
    public static boolean hasNoSubMinute(Instant instant) {
        return instant.atZone(ZONE).getSecond() == 0 && instant.atZone(ZONE).getNano() == 0;
    }
}
