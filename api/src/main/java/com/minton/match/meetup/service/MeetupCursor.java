package com.minton.match.meetup.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.error.MeetupErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

/**
 * 목록을 이어 불러오는 자리표 (D23).
 *
 * <p>쪽 번호를 쓰지 않는 이유는 새 글이 올라오면 같은 글이 두 번 보이거나 건너뛰기 때문이다. 마지막으로 본 글의 자리를 그대로 들고 간다.
 *
 * <p>정렬이 두 묶음(내 급수로 갈 수 있는 글 먼저, 그다음 나머지)이므로 어느 묶음까지 봤는지도 함께 담는다. 비회원처럼 묶음을 가르지 않는
 * 경우에는 {@code forMe}가 {@code null}이다. 묶음을 적어 두지 않으면 다음 쪽에서 처음부터 다시 읽어 같은 글이 두 번 나온다.
 *
 * <p>앱은 속을 들여다보지 않고 받은 값을 그대로 돌려준다. 형식은 언제든 바뀔 수 있다.
 */
public record MeetupCursor(Boolean forMe, Instant startAt, long id) {

    private static final String SEPARATOR = "|";

    /** 내 급수로 갈 수 있는 글 묶음. */
    private static final String FOR_ME = "A";

    /** 그 나머지 묶음. */
    private static final String OTHERS = "B";

    /** 묶음을 가르지 않음 (비회원, 급수를 넣지 않은 회원). */
    private static final String SINGLE = "N";

    /**
     * 자리표에 담긴 시각이 들어갈 수 있는 범위.
     *
     * <p>손으로 만든 자리표에 아주 큰 수가 들어오면 데이터베이스의 {@code DATETIME} 범위를 넘어 조회에서
     * 터진다. 모집 글은 오늘부터 60일 뒤까지만 올릴 수 있으므로 이 범위를 벗어난 값은 올바른 자리표가 아니다.
     */
    private static final Instant MIN_START_AT = Instant.parse("2000-01-01T00:00:00Z");

    private static final Instant MAX_START_AT = Instant.parse("2200-01-01T00:00:00Z");

    public String encode() {
        String raw = phase() + SEPARATOR + startAt.toEpochMilli() + SEPARATOR + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private String phase() {
        if (forMe == null) {
            return SINGLE;
        }
        return forMe ? FOR_ME : OTHERS;
    }

    private static Instant toStartAt(String epochMillis) {
        Instant startAt = Instant.ofEpochMilli(Long.parseLong(epochMillis));
        if (startAt.isBefore(MIN_START_AT) || startAt.isAfter(MAX_START_AT)) {
            throw new IllegalArgumentException("자리표의 시각이 범위를 벗어남: " + startAt);
        }
        return startAt;
    }

    private static Boolean toForMe(String phase) {
        return switch (phase) {
            case FOR_ME -> Boolean.TRUE;
            case OTHERS -> Boolean.FALSE;
            case SINGLE -> null;
            default -> throw new IllegalArgumentException("묶음 표시가 맞지 않음: " + phase);
        };
    }

    /** 앱이 돌려준 값을 읽는다. 깨져 있으면 처음부터 다시 부르게 한다. */
    public static MeetupCursor decode(String encoded) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\" + SEPARATOR);
            if (parts.length != 3) {
                throw new IllegalArgumentException("자리표 형식이 맞지 않음");
            }
            return new MeetupCursor(
                    toForMe(parts[0]), toStartAt(parts[1]), Long.parseLong(parts[2]));
        } catch (RuntimeException e) {
            throw new BusinessException(MeetupErrorCode.INVALID_CURSOR, e.getMessage());
        }
    }
}
