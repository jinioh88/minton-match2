package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.MeetupChangedField;
import com.minton.match.meetup.domain.Meetup;
import java.util.Set;

/**
 * 글을 고친 결과.
 *
 * <p>{@code changed}가 거짓이면 <b>저장할 것이 없었다는 뜻이다.</b> 판을 올리지 않고 알림도 만들지 않는다. 바꾼 것 없이 저장을 누른
 * 경우와, 답을 놓치고 같은 내용을 다시 보낸 경우가 여기 해당한다 (web R9 ⑤).
 *
 * @param notifiableFields 신청자와 참가자에게 푸시로 알릴 항목 (B4). 일시·동네·장소만 들어간다
 * @param seatConditionsTouched 빈자리가 생겼을 수 있는지 (N11). 구간·성별 조건·동네·일시를 건드렸으면 참이다
 */
public record MeetupUpdateResult(
        Meetup meetup,
        boolean changed,
        Set<MeetupChangedField> notifiableFields,
        boolean seatConditionsTouched) {

    static MeetupUpdateResult unchanged(Meetup meetup) {
        return new MeetupUpdateResult(meetup, false, Set.of(), false);
    }

    static MeetupUpdateResult changed(
            Meetup meetup, Set<MeetupChangedField> notifiableFields, boolean seatConditionsTouched) {
        return new MeetupUpdateResult(meetup, true, Set.copyOf(notifiableFields), seatConditionsTouched);
    }
}
