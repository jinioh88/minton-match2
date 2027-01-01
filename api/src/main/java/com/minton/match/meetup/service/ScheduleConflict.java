package com.minton.match.meetup.service;

/**
 * 같은 시간에 이미 가기로 한 모임이 있는지 (D40, D56).
 *
 * <p>서버는 신청을 <b>막지 않고 알려만 준다.</b> 이동 시간과 실제 참석 가능 여부를 서버가 판단할 수 없고, 한쪽이 거절될 수도 있어 여러 곳에
 * 신청하는 편이 합리적이기 때문이다.
 *
 * <p>지금 보고 있는 글 자신은 세지 않는다. 내가 신청했거나 참가 중인 글을 열면 자기 자신과 겹치기 때문이다.
 */
public record ScheduleConflict(Kind kind, Long meetupId) {

    private static final ScheduleConflict NONE = new ScheduleConflict(Kind.NONE, null);

    public static ScheduleConflict none() {
        return NONE;
    }

    public static ScheduleConflict applied(Long meetupId) {
        return new ScheduleConflict(Kind.APPLIED, meetupId);
    }

    public static ScheduleConflict going(Long meetupId) {
        return new ScheduleConflict(Kind.GOING, meetupId);
    }

    /** 겹치는 모임의 종류. */
    public enum Kind {
        /** 겹치는 모임이 없다. */
        NONE,

        /** 같은 시간에 승인을 기다리는 신청이 있다. `같은 시간에 신청한 모임이 있어요` */
        APPLIED,

        /** 같은 시간에 참가 중이거나 내가 연 모임이 있다. `같은 시간에 가기로 한 모임이 있어요` */
        GOING
    }
}
