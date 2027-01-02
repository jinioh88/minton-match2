package com.minton.match.meetup.domain;

import com.minton.match.common.reference.Area;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * <b>신청할 때의 일시·동네·장소·참가비</b> (app R10 ①).
 *
 * <p>신청과 참가에 함께 남긴다. 신청할 때의 급수를 남기는 것(D51)과 같은 방식이다.
 *
 * <p>글 쪽에 "마지막으로 바뀐 시각"을 두지 않은 이유는 두 가지다. 그 방식이면 내가 신청하기 <b>전에</b> 바뀐 것까지 걸리고, 일시가
 * 바뀌었다가 <b>원래대로 돌아온</b> 것을 가릴 수 없다(N15). 신청할 때의 값을 붙여 두면 "신청할 때와 지금"만 견주게 되어 둘 다 풀린다.
 *
 * <p>참가에도 복사하는 이유는 <b>N10</b> 때문이다. 늦은 취소 예외는 "바뀌기 전에 신청한 사람 모두"에게 적용되고 기다리던 신청이 바뀐 뒤에
 * 승인됐어도 같다. 승인할 때가 아니라 <b>신청할 때의 값</b>을 그대로 옮겨야 그 규칙이 지켜진다.
 */
@Embeddable
public class MeetupSnapshot {

    @Column(name = "applied_start_at")
    private Instant startAt;

    @Column(name = "applied_end_at")
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "applied_area", length = 30)
    private Area area;

    @Column(name = "applied_place_name", length = 30)
    private String placeName;

    @Column(name = "applied_fee_won")
    private Integer feeWon;

    protected MeetupSnapshot() {}

    private MeetupSnapshot(Instant startAt, Instant endAt, Area area, String placeName, Integer feeWon) {
        this.startAt = startAt;
        this.endAt = endAt;
        this.area = area;
        this.placeName = placeName;
        this.feeWon = feeWon;
    }

    public static MeetupSnapshot of(Meetup meetup) {
        return new MeetupSnapshot(
                meetup.startAt(), meetup.endAt(), meetup.area(), meetup.placeName(), meetup.feeWon());
    }

    /** 참가 기록에 신청할 때의 값을 그대로 옮긴다 (N10). */
    public static MeetupSnapshot copyOf(MeetupSnapshot other) {
        return new MeetupSnapshot(other.startAt, other.endAt, other.area, other.placeName, other.feeWon);
    }

    /**
     * 지금 글과 달라진 항목 (app R10 ①).
     *
     * <p>원래대로 돌아왔으면 비어 있다. 달라진 것을 늘 "신청할 때와 지금"으로만 견주기 때문이다.
     */
    public Set<MeetupChangedField> changesAgainst(Meetup meetup) {
        Set<MeetupChangedField> changed = new LinkedHashSet<>();
        if (!Objects.equals(startAt, meetup.startAt())) {
            changed.add(MeetupChangedField.START_AT);
        }
        if (!Objects.equals(endAt, meetup.endAt())) {
            changed.add(MeetupChangedField.END_AT);
        }
        if (area != meetup.area()) {
            changed.add(MeetupChangedField.AREA);
        }
        if (!Objects.equals(placeName, meetup.placeName())) {
            changed.add(MeetupChangedField.PLACE_NAME);
        }
        if (!Objects.equals(feeWon, meetup.feeWon())) {
            changed.add(MeetupChangedField.FEE_WON);
        }
        return changed;
    }

    /**
     * 늦은 취소 예외에 드는지 (N3, N10, N15).
     *
     * <p>일시나 장소가 신청한 뒤에 바뀌었으면 참이다. <b>참가비만 바뀐 것은 해당하지 않고</b>(app의 화면 제안),
     * <b>원래대로 돌아오면 다시 거짓</b>이다(N15).
     */
    public boolean exemptsLateCancellation(Meetup meetup) {
        return changesAgainst(meetup).stream().anyMatch(MeetupChangedField::isNotifiable);
    }

    public Instant startAt() {
        return startAt;
    }

    public Instant endAt() {
        return endAt;
    }

    public Area area() {
        return area;
    }

    public String placeName() {
        return placeName;
    }

    public Integer feeWon() {
        return feeWon;
    }
}
