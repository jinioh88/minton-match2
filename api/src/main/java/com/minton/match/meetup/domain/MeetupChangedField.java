package com.minton.match.meetup.domain;

/**
 * 신청할 때와 달라진 항목 (app R10 ①).
 *
 * <p>두 군데에 쓴다. 신청자와 참가자에게 <b>무엇이 바뀌었는지</b> 보여주고(상세의 `신청한 뒤 바뀌었어요`), 글을 고칠 때 <b>푸시를 보낼지</b>
 * 가린다.
 *
 * <p><b>푸시로 알리는 것은 일시·동네·장소뿐이다</b>(B4). 참가비는 화면에서만 보여준다(app의 화면 제안). 그래서 {@link #FEE_WON}은
 * {@code changedSinceApplied}에는 들어가지만 알림을 만들지는 않는다.
 */
public enum MeetupChangedField {
    START_AT,
    END_AT,
    AREA,
    PLACE_NAME,
    FEE_WON;

    /** 푸시로 알리는 항목인지 (B4). */
    public boolean isNotifiable() {
        return this != FEE_WON;
    }
}
