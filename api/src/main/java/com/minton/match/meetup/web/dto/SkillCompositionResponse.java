package com.minton.match.meetup.web.dto;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.service.MeetupView;
import java.util.List;
import java.util.Map;

/** 급수별 인원수 (B9). 주최자(D29), 확보한 인원, 승인된 참가자를 합친 수다. */
public record SkillCompositionResponse(SkillLevel skillLevel, int count) {

    public static List<SkillCompositionResponse> of(MeetupView view) {
        return view.composition().entrySet().stream()
                .map(SkillCompositionResponse::from)
                .toList();
    }

    private static SkillCompositionResponse from(Map.Entry<SkillLevel, Integer> entry) {
        return new SkillCompositionResponse(entry.getKey(), entry.getValue());
    }
}
