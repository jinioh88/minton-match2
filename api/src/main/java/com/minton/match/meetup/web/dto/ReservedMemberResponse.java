package com.minton.match.meetup.web.dto;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.ReservedCount;
import com.minton.match.meetup.service.MeetupViewer;
import java.util.Comparator;
import java.util.List;

/**
 * 이미 확보한 인원 (B9). <b>주최자 본인에게만 나간다</b> (web R9 ①).
 *
 * <p>급수 구성({@code composition})은 주최자와 확보한 인원, 참가자를 합친 수여서 수정 화면을 채울 수 없다. 합치기 전의 값이 따로
 * 필요하다.
 *
 * <p>주최자에게만 주는 이유는, 이 값을 급수 구성에서 빼면 <b>참가자의 급수별 인원</b>이 나오기 때문이다. 급수 구성은 누구나 볼 수 있게 열어
 * 두었지만(B9) 그 내역까지 열지는 않는다.
 */
public record ReservedMemberResponse(SkillLevel skillLevel, int count) {

    /** 주최자가 아니면 {@code null}. 확보한 인원이 없으면 빈 목록이다. */
    public static List<ReservedMemberResponse> of(Meetup meetup, MeetupViewer viewer) {
        if (!meetup.isHostedBy(viewer.memberId())) {
            return null;
        }
        return meetup.reservedCounts().stream()
                .sorted(Comparator.comparingInt((ReservedCount each) -> each.skillLevel().order())
                        .reversed())
                .map(each -> new ReservedMemberResponse(each.skillLevel(), each.headCount()))
                .toList();
    }
}
