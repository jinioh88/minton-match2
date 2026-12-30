package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.MeetupType;
import com.minton.match.meetup.service.MeetupViewer;
import com.minton.match.member.web.dto.AreaResponse;
import java.time.Instant;
import java.util.List;

/**
 * 모집 글 상세 (A02, W01).
 *
 * <p>카드에 설명, 주최자, 신청 가능 여부를 더한 것이다. 공유 페이지도 같은 응답을 쓰고, 비회원에게는 {@code host}가 빠진다(B5, L8).
 *
 * <p>취소된 글은 일시와 장소까지만 보여준다(D31). 급수 구성은 비우고 설명과 주최자는 넣지 않는다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeetupDetailResponse(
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
        Integer feeWon,
        String description,
        MeetupHostResponse host,
        MeetupEligibilityResponse myEligibility,
        Instant createdAt) {

    public static MeetupDetailResponse of(Meetup meetup, MeetupViewer viewer, boolean profileRequired) {
        boolean canceled = meetup.status() == MeetupStatus.CANCELED;
        return new MeetupDetailResponse(
                meetup.id(),
                meetup.type(),
                meetup.status(),
                meetup.startAt(),
                meetup.endAt(),
                AreaResponse.from(meetup.area()),
                meetup.placeName(),
                MeetupCardResponse.slots(meetup, viewer),
                SkillCompositionResponse.of(meetup),
                meetup.isBeginnerWelcome(),
                meetup.beginnerSeatsLeft(),
                MeetupCardResponse.forMe(meetup, viewer),
                meetup.genderCondition(),
                MeetupCardResponse.matchTypes(meetup),
                meetup.feeWon(),
                canceled ? null : meetup.description(),
                canceled ? null : MeetupHostResponse.of(meetup, viewer),
                MeetupEligibilityResponse.of(meetup, viewer, profileRequired),
                meetup.createdAt());
    }
}
