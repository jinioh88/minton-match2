package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.MeetupType;
import com.minton.match.meetup.service.MeetupView;
import com.minton.match.meetup.service.MeetupViewer;
import com.minton.match.member.web.dto.AreaResponse;
import java.time.Instant;
import java.util.List;

/**
 * 목록에 쓰는 모집 글 카드 (A01).
 *
 * @param beginnerWelcome 초심을 받는 구간이 있으면 참. <b>자리가 찼어도 참이다</b>(B7)
 * @param beginnerSeatsLeft 초심이 들어갈 수 있는 구간의 남은 자리 합계. 배지는 이 값이 1 이상일 때만 보인다(D22)
 * @param forMe 내 급수로 갈 수 있는 글인지. 정렬과 `내 급수만` 필터가 쓰는 값과 같다(D23)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeetupCardResponse(
        Long meetupId,
        MeetupType type,
        MeetupStatus status,
        Instant startAt,
        Instant endAt,
        AreaResponse area,
        String placeName,
        List<MeetupSlotResponse> slots,
        List<SkillCompositionResponse> composition,
        boolean beginnerWelcome,
        int beginnerSeatsLeft,
        Boolean forMe,
        GenderCondition genderCondition,
        List<MatchType> matchTypes,
        Integer feeWon) {

    public static MeetupCardResponse of(MeetupView view, MeetupViewer viewer) {
        Meetup meetup = view.meetup();
        return new MeetupCardResponse(
                meetup.id(),
                meetup.type(),
                meetup.status(),
                meetup.startAt(),
                meetup.endAt(),
                AreaResponse.from(meetup.area()),
                meetup.placeName(),
                slots(view, viewer),
                SkillCompositionResponse.of(view),
                view.beginnerWelcome(),
                view.beginnerSeatsLeft(),
                forMe(view, viewer),
                meetup.genderCondition(),
                matchTypes(meetup),
                meetup.feeWon());
    }

    static List<MeetupSlotResponse> slots(MeetupView view, MeetupViewer viewer) {
        return view.meetup().slots().stream()
                .map(slot -> MeetupSlotResponse.of(view, slot, viewer))
                .toList();
    }

    /** 급수를 가진 회원에게만 참·거짓을 준다. 비회원에게는 가릴 기준이 없다. */
    static Boolean forMe(MeetupView view, MeetupViewer viewer) {
        if (!viewer.hasSkillLevel()) {
            return null;
        }
        return view.isForMember(viewer.memberId(), viewer.skillLevel(), viewer.gender());
    }

    /** 고른 순서가 아니라 enum 순서로 돌려준다. 화면이 늘 같은 차례로 보여줄 수 있다. */
    static List<MatchType> matchTypes(Meetup meetup) {
        return java.util.Arrays.stream(MatchType.values())
                .filter(meetup.matchTypes()::contains)
                .toList();
    }
}
