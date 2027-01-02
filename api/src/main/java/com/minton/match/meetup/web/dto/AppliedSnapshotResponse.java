package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.MeetupSnapshot;
import com.minton.match.member.web.dto.AreaResponse;
import java.time.Instant;

/**
 * <b>내가 신청할 때의</b> 일시·동네·장소·참가비 (app R10 ①).
 *
 * <p>화면은 이 값과 지금 글을 견주어 `신청한 뒤 바뀌었어요`를 보여준다. 여러 번 바뀌어도 신청할 때와 지금만 견주므로,
 * 원래대로 돌아왔으면 아무것도 보여주지 않는다 (N15).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AppliedSnapshotResponse(
        Instant startAt, Instant endAt, AreaResponse area, String placeName, Integer feeWon) {

    /** 2027-W02 전에 만들어진 신청에는 없다. 그때는 {@code null}이라 항목 자체가 빠진다. */
    public static AppliedSnapshotResponse of(MeetupSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        return new AppliedSnapshotResponse(
                snapshot.startAt(),
                snapshot.endAt(),
                AreaResponse.from(snapshot.area()),
                snapshot.placeName(),
                snapshot.feeWon());
    }
}
